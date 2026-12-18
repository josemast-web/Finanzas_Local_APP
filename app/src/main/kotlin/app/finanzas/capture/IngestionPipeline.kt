package app.finanzas.capture

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.EventAliasEntity
import app.finanzas.data.db.EvidenceRole
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.ParseAttemptEntity
import app.finanzas.data.db.ParseState
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TimeBasis
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionEvidenceEntity
import app.finanzas.data.db.TrustState
import app.finanzas.domain.AccountMatch
import app.finanzas.domain.AccountResolver
import app.finanzas.domain.CaptureDecision
import app.finanzas.domain.ExpenseCategoryNote
import app.finanzas.domain.LedgerTime
import app.finanzas.parser.BancolombiaParser
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.MessageMasker
import app.finanzas.parser.NotificationTransferMasker
import app.finanzas.parser.NotificationTransferParser
import app.finanzas.parser.ParseFailure
import app.finanzas.parser.ParseResult
import app.finanzas.parser.ParsedTransaction
import app.finanzas.parser.ParserRegistry
import app.finanzas.parser.SanitizationResult
import app.finanzas.parser.SanitizedMessage
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode
import app.finanzas.security.EventIdentity
import java.security.GeneralSecurityException
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One OS capture held in memory. [body] is the original text and is never logged or stored. */
class CaptureInput(
    val route: CaptureRoute,
    val senderKey: String,
    val body: String?,
    val sourceTimeMs: Long,
    val captureTimeMs: Long,
    val native: CaptureNative,
    val bodyCandidates: List<String> = listOfNotNull(body)
)

data class CaptureNative(val locator: String, val subscriptionScope: String, val imported: Boolean = false)

enum class IngestOutcome {
    IGNORED,
    DISCARDED_OTP,
    DUPLICATE,
    STORED_METADATA,
    STORED_PENDING,
    STORED_CONFIRMED
}

/** Prepared evidence; built before the database transaction so no body crosses into it. */
private class Prepared(val raw: RawMessageEntity, val parsed: ParsedTransaction?, val parseResult: ParseResult?)

/**
 * Pipeline from docs/02: source policy -> sanitization / OTP discard -> event identity ->
 * atomic evidence insert -> parse -> account resolution -> status decision.
 */
class IngestionPipeline(
    private val db: FinanzasDatabase,
    private val keys: FingerprintKeys,
    private val restoreLock: Mutex,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    suspend fun ingest(input: CaptureInput, source: EnrolledSource?): IngestOutcome {
        val notificationBank = source?.bankId?.takeIf {
            input.route == CaptureRoute.NOTIFICATION && it in setOf(SupportedBanks.NEQUI, SupportedBanks.NU)
        }
        val sanitized = input.bodyCandidates.asSequence().map { body ->
            when {
                notificationBank != null -> NotificationTransferMasker.sanitize(notificationBank, body)
                source != null && source.bankId != SupportedBanks.BANCOLOMBIA ->
                    SanitizationResult.MetadataOnly("UNSUPPORTED_SANITIZER")
                else -> MessageMasker.sanitize(body)
            }
        }.firstOrNull { it is SanitizationResult.Sanitized || it is SanitizationResult.Dropped }
            ?: input.bodyCandidates.firstOrNull()?.let { SanitizationResult.MetadataOnly("UNSUPPORTED_SANITIZER") }
        return when {
            // Unknown senders are stored only when the text matches a known bank template.
            source == null && sanitized !is SanitizationResult.Sanitized && sanitized !is SanitizationResult.Dropped ->
                IngestOutcome.IGNORED
            sanitized is SanitizationResult.Dropped -> discard(sanitized)
            else -> store(input, source, sanitized)
        }
    }

    /** Neither an OTP nor a recognized service notice (card on/off, limits) is stored. */
    private fun discard(dropped: SanitizationResult.Dropped): IngestOutcome =
        if (dropped.reasonCode == MessageMasker.SERVICE_NOTICE) {
            AppLog.debug(DiagnosticCode.SERVICE_NOTICE_DISCARDED)
            IngestOutcome.IGNORED
        } else {
            AppLog.debug(DiagnosticCode.OTP_DISCARDED)
            IngestOutcome.DISCARDED_OTP
        }

    private suspend fun store(
        input: CaptureInput,
        source: EnrolledSource?,
        sanitized: SanitizationResult?
    ): IngestOutcome {
        return restoreLock.withLock {
            val identity = fingerprint(input) ?: return@withLock storeWithoutIdentity(input, source, sanitized)
            val prepared = prepare(input, source, sanitized, identity.first)
            try {
                db.withTransaction { persist(prepared, identity.second, identity.first, input.native.imported) }
            } catch (e: SQLiteConstraintException) {
                // A concurrent worker inserted the same alias first (DED-05).
                IngestOutcome.DUPLICATE
            }
        }
    }

    /** Matches existing event identity only. This path never ingests or reprocesses a movement. */
    suspend fun fillMerchant(input: CaptureInput, source: EnrolledSource): Int = restoreLock.withLock {
        if (input.route != CaptureRoute.SMS || source.bankId != SupportedBanks.BANCOLOMBIA) return@withLock 0
        val safe = input.body?.let { app.finanzas.parser.MessageMasker.sanitize(it) } as? SanitizationResult.Sanitized
            ?: return@withLock 0
        val merchant = safe.merchant ?: return@withLock 0
        val prepared = prepare(input, source, safe, 0)
        if (prepared.parsed == null) return@withLock 0
        val (epoch, alias) = fingerprint(input) ?: return@withLock 0
        db.withTransaction {
            val known = db.evidence().findAlias("sms-fp-e$epoch", alias) ?: return@withTransaction 0
            db.classifications().fillMerchant(known.rawMessageId, merchant)
        }
    }

    /** Returns (keyEpoch, alias) or null when no key can be created. */
    private suspend fun fingerprint(input: CaptureInput): Pair<Int, String>? {
        repeat(2) {
            val key = keys.active() ?: return null
            try {
                val alias = EventIdentity.fingerprint(
                    key.key,
                    input.route.name,
                    input.senderKey,
                    input.sourceTimeMs,
                    input.native.locator,
                    input.native.subscriptionScope,
                    input.body.orEmpty()
                )
                return key.epoch to alias
            } catch (e: GeneralSecurityException) {
                keys.rotate()
            } catch (e: IllegalArgumentException) {
                return null
            }
        }
        return null
    }

    private fun prepare(
        input: CaptureInput,
        source: EnrolledSource?,
        sanitized: SanitizationResult?,
        epoch: Int
    ): Prepared {
        val trust = if (source != null) TrustState.ENROLLED_SOURCE else TrustState.UNKNOWN_SOURCE
        val storedKey = input.senderKey.takeIf { source != null || isStorableKey(input) }
        val base = RawMessageEntity(
            id = newId(),
            sourceKind = input.route.toCaptureSource(),
            sourceKey = storedKey,
            bankId = source?.bankId ?: SupportedBanks.BANCOLOMBIA.takeIf { sanitized is SanitizationResult.Sanitized },
            sanitizedBody = null,
            sourceTimestampMs = input.sourceTimeMs,
            capturedAtMs = input.captureTimeMs,
            sanitizerVersion = null,
            parserVersion = null,
            trust = trust,
            parseState = ParseState.NOT_RUN,
            reasonCode = null,
            pendingReason = null,
            keyEpoch = epoch
        )
        return when (sanitized) {
            null -> Prepared(
                base.copy(
                    parseState = ParseState.REDACTED,
                    reasonCode = "NO_CONTENT",
                    pendingReason = PendingReason.REDACTED
                ),
                null,
                null
            )
            is SanitizationResult.MetadataOnly -> Prepared(
                base.copy(
                    parseState = ParseState.UNSAFE_TO_STORE,
                    reasonCode = sanitized.reasonCode,
                    pendingReason = PendingReason.METADATA_ONLY
                ),
                null,
                null
            )
            is SanitizationResult.Sanitized -> parse(base, sanitized, source, input)
            is SanitizationResult.Dropped -> error("DROPPED_NOT_PERSISTED")
        }
    }

    private fun parse(
        base: RawMessageEntity,
        sanitized: SanitizationResult.Sanitized,
        source: EnrolledSource?,
        input: CaptureInput
    ): Prepared {
        val withBody = base.copy(sanitizedBody = sanitized.body, sanitizerVersion = sanitized.sanitizerVersion)
        val format = source?.amountFormat
        if (source == null) {
            return Prepared(withBody.copy(pendingReason = PendingReason.UNKNOWN_SOURCE), null, null)
        }
        if (format == null) {
            return Prepared(
                withBody.copy(reasonCode = "FORMAT_NOT_SET", pendingReason = PendingReason.PARSE_FAILURE),
                null,
                null
            )
        }
        val message = SanitizedMessage(
            source.bankId ?: SupportedBanks.BANCOLOMBIA,
            input.route.toCaptureSource(),
            sanitized.body,
            input.sourceTimeMs,
            input.captureTimeMs,
            merchant = sanitized.merchant
        )
        val parser = when (source.bankId) {
            SupportedBanks.NEQUI, SupportedBanks.NU -> NotificationTransferParser(source.bankId, format)
            else -> BancolombiaParser(format)
        }
        return when (val result = ParserRegistry(listOf(parser)).parse(message)) {
            is ParseResult.Success -> Prepared(
                withBody.copy(parseState = ParseState.SUCCESS, parserVersion = result.transaction.parserVersion),
                result.transaction,
                result
            )
            is ParseResult.Failure -> Prepared(
                withBody.copy(
                    parseState = ParseState.FAILURE,
                    reasonCode = result.reason.name,
                    pendingReason = if (result.reason == ParseFailure.MISSING_AMOUNT) {
                        PendingReason.INCOME_AMOUNT_MISSING
                    } else {
                        PendingReason.PARSE_FAILURE
                    }
                ),
                null,
                result
            )
            is ParseResult.NotTransaction -> Prepared(
                withBody.copy(parseState = ParseState.NOT_TRANSACTION, reasonCode = result.reasonCode),
                null,
                result
            )
        }
    }

    private suspend fun persist(prepared: Prepared, alias: String, epoch: Int, imported: Boolean): IngestOutcome {
        val raw = prepared.raw
        val namespace = "${raw.sourceKind.name.lowercase()}-fp-e$epoch"
        val known = db.evidence().findAlias(namespace, alias)
        if (known != null) return upgradeKnown(known.rawMessageId, prepared, imported)
        db.evidence().insertRaw(raw)
        db.evidence().insertAlias(EventAliasEntity(namespace, alias, raw.id, epoch))
        recordAttempt(raw, prepared.parseResult)
        val parsed = prepared.parsed ?: return IngestOutcome.STORED_METADATA
        return createMovement(raw, parsed, imported)
    }

    /**
     * Same event seen again. Evidence that was metadata-only or failed under an older
     * sanitizer/parser is upgraded once the current one reads it, unless it already has a
     * movement or an owner decision. Everything else stays a duplicate.
     */
    private suspend fun upgradeKnown(rawId: String, prepared: Prepared, imported: Boolean): IngestOutcome {
        val parsed = prepared.parsed ?: return IngestOutcome.DUPLICATE
        val stored = db.evidence().getRaw(rawId) ?: return IngestOutcome.DUPLICATE
        val upgradable = stored.parseState != ParseState.SUCCESS &&
            stored.parseState != ParseState.NOT_TRANSACTION &&
            db.evidence().evidenceCount(rawId) == 0 &&
            db.evidence().rawDecisionCount(rawId) == 0
        if (!upgradable) return IngestOutcome.DUPLICATE
        val fresh = prepared.raw
        val updated = stored.copy(
            bankId = fresh.bankId ?: stored.bankId,
            sanitizedBody = fresh.sanitizedBody,
            sanitizerVersion = fresh.sanitizerVersion,
            parserVersion = fresh.parserVersion,
            trust = fresh.trust,
            parseState = fresh.parseState,
            reasonCode = fresh.reasonCode,
            pendingReason = fresh.pendingReason
        )
        db.evidence().updateRaw(updated)
        recordAttempt(updated, prepared.parseResult)
        return createMovement(updated, parsed, imported)
    }

    private suspend fun recordAttempt(raw: RawMessageEntity, result: ParseResult?) {
        if (result == null) return
        db.evidence().insertParseAttempt(
            ParseAttemptEntity(
                rawMessageId = raw.id,
                parserVersion = raw.parserVersion ?: 0,
                result = result::class.simpleName.orEmpty().uppercase(),
                reason = raw.reasonCode,
                createdAtMs = raw.capturedAtMs
            )
        )
    }

    private suspend fun createMovement(
        raw: RawMessageEntity,
        parsed: ParsedTransaction,
        imported: Boolean
    ): IngestOutcome {
        val owned = ownedCandidates(raw, parsed)
        val account = AccountResolver.resolve(owned.map { it.id })
        val accountId = (account as? AccountMatch.Resolved)?.accountId
        val occurredAt = LedgerTime.toStoragePreservingSeconds(parsed.occurredAt)
        val txId = newId()
        val similar = accountId != null &&
            db.transactions().findSimilar(
                excludeId = txId,
                accountId = accountId,
                type = parsed.type,
                amountMinor = parsed.amountMinor,
                from = LedgerTime.toStorage(parsed.occurredAt.minusMinutes(CaptureDecision.SIMILAR_WINDOW_MINUTES)),
                to = LedgerTime.toStorage(parsed.occurredAt.plusMinutes(CaptureDecision.SIMILAR_WINDOW_MINUTES))
            ).isNotEmpty()
        val outcome = CaptureDecision.decide(raw.trust, account, parsed.type, similar, parsed.requiresReview)
        // Only deterministic expenses bypass imported-history review.
        val booked = !imported || parsed.deterministic
        val status = if (booked) outcome.status else LedgerStatus.PENDING
        val transaction = TransactionEntity(
            id = txId,
            accountId = accountId,
            type = parsed.type,
            amountMinor = parsed.amountMinor,
            occurredAt = occurredAt,
            zoneId = LedgerTime.ZONE_ID,
            timeBasis = if (parsed.timeFromSource) TimeBasis.SOURCE_FALLBACK else TimeBasis.BANK_TEXT,
            status = status,
            pendingReason = if (booked || parsed.type == app.finanzas.parser.TxType.INCOME) {
                outcome.reason
            } else {
                PendingReason.IMPORTED_REVIEW
            },
            categoryId = null,
            description = null,
            note = capturedCategoryNote(status, parsed.type),
            origin = if (imported) Origin.IMPORTED else Origin.CAPTURED,
            transferGroupId = null,
            derivedAmountMinor = parsed.amountMinor,
            derivedType = parsed.type,
            derivedOccurredAt = occurredAt,
            derivedAccountLast4 = parsed.sourceAccountLast4 ?: if (parsed.sourceCardLast4 != null) {
                owned.singleOrNull { it.id == accountId }?.last4
            } else {
                null
            },
            counterpartyLast4 = parsed.counterpartyLast4,
            merchant = parsed.merchant,
            revision = 1,
            createdAtMs = raw.capturedAtMs,
            updatedAtMs = raw.capturedAtMs
        )
        return bookMovement(transaction, raw)
    }

    private suspend fun bookMovement(transaction: TransactionEntity, raw: RawMessageEntity): IngestOutcome {
        val txId = transaction.id
        val rules = app.finanzas.data.RuleApplication(db)
        val patch = rules.plan(transaction, db.automation().rules(), raw)
        db.transactions().insert(transaction)
        rules.apply(transaction, patch)
        db.evidence().insertEvidence(TransactionEvidenceEntity(txId, raw.id, EvidenceRole.PRIMARY))
        app.finanzas.data.TransferAutomation(db).search()
        val finalStatus = db.transactions().get(txId)?.status
        return if (finalStatus ==
            LedgerStatus.CONFIRMED
        ) {
            IngestOutcome.STORED_CONFIRMED
        } else {
            IngestOutcome.STORED_PENDING
        }
    }

    /**
     * An enrolled debit card uses its explicit account mapping. Other SMS use account last4.
     * Nequi/Nu notifications carry no account digits, so a single owned
     * account of that bank is used; zero or several accounts stay unresolved for review.
     */
    private suspend fun ownedCandidates(raw: RawMessageEntity, parsed: ParsedTransaction): List<AccountEntity> {
        val last4 = parsed.sourceAccountLast4
        val cardLast4 = parsed.sourceCardLast4
        val bank = raw.bankId
        return when {
            cardLast4 != null -> db.accounts().findOwnedByDebitCardLast4(cardLast4)
                .filter { it.bankId == bank }
            last4 != null -> db.accounts().findOwnedByLast4(last4)
                .filter { it.bankId == null || it.bankId == bank }
            bank != null && bank in NO_DIGIT_BANKS -> db.accounts().findOwnedByBank(bank)
            else -> emptyList()
        }
    }

    /** Without a fingerprint key, keep metadata only and send it to review (no dedup possible). */
    private suspend fun storeWithoutIdentity(
        input: CaptureInput,
        source: EnrolledSource?,
        sanitized: SanitizationResult?
    ): IngestOutcome {
        AppLog.error(DiagnosticCode.KEY_UNAVAILABLE)
        val raw = prepare(input, source, null, 0).raw.copy(
            parseState = ParseState.NOT_RUN,
            reasonCode = if (sanitized == null) "NO_CONTENT" else "KEY_UNAVAILABLE",
            pendingReason = PendingReason.METADATA_ONLY
        )
        db.evidence().insertRaw(raw)
        return IngestOutcome.STORED_METADATA
    }

    private fun isStorableKey(input: CaptureInput): Boolean = when (input.route) {
        CaptureRoute.SMS -> SourceRules.isStorableSmsCandidate(input.senderKey)
        CaptureRoute.NOTIFICATION -> SourceRules.isValidPackage(input.senderKey)
    }
}

/** Banks whose notifications carry no account digits. */
private val NO_DIGIT_BANKS = setOf(SupportedBanks.NEQUI, SupportedBanks.NU)

internal fun CaptureRoute.toCaptureSource(): CaptureSource = when (this) {
    CaptureRoute.SMS -> CaptureSource.SMS
    CaptureRoute.NOTIFICATION -> CaptureSource.NOTIFICATION
}

private fun capturedCategoryNote(status: LedgerStatus, type: app.finanzas.parser.TxType): String? =
    ExpenseCategoryNote.TEXT.takeIf { status == LedgerStatus.CONFIRMED && type == app.finanzas.parser.TxType.EXPENSE }
