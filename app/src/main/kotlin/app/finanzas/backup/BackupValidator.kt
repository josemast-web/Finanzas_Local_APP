package app.finanzas.backup

import app.finanzas.data.db.TransferState
import app.finanzas.domain.LedgerTime
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.MessageMasker
import app.finanzas.parser.NotificationTransferMasker
import app.finanzas.parser.SanitizationResult
import app.finanzas.parser.TxType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/**
 * Full validation before any live write (docs/04 restore step 5). Returns null when valid,
 * otherwise a short ASCII detail code. Includes a privacy invariant: stored evidence must
 * already be in sanitized form, so a crafted file cannot inject unsanitized message text.
 */
object BackupValidator {
    private const val MAX_ROWS = 1_000_000
    private const val MAX_LABEL = 40
    private const val MAX_NOTE = 200
    private val last4 = Regex("^[0-9]{4}$")

    fun validate(s: BackupSnapshot): String? = sequenceOf(
        { header(s) },
        { sizes(s) },
        { uniqueness(s) },
        { accounts(s) },
        { debitCards(s) },
        { transactions(s) },
        { references(s) },
        { transfers(s) },
        { evidencePrivacy(s) },
        { ClassificationValidation.validate(s) },
        { AutomationValidation.validate(s) },
        { PlanningValidation.validate(s) }
    ).firstNotNullOfOrNull { it() }

    private fun header(s: BackupSnapshot): String? = when {
        s.schemaVersion != BackupSnapshot.SCHEMA_VERSION -> "SCHEMA"
        s.currency != "COP" -> "CURRENCY"
        runCatching { ZoneId.of(s.zoneId) }.isFailure -> "ZONE"
        else -> null
    }

    private fun sizes(s: BackupSnapshot): String? {
        val lists = listOf(
            s.accounts, s.debitCards, s.categories, s.rawMessages, s.aliases, s.parseAttempts, s.transactions,
            s.evidence, s.overrides, s.decisions, s.transferGroups, s.keyEpochs, s.tags, s.transactionTags, s.splits
        )
        return "TOO_MANY_ROWS".takeIf { lists.any { it.size > MAX_ROWS } }
    }

    private fun uniqueness(s: BackupSnapshot): String? = when {
        dup(s.accounts.map { it.id }) -> "DUP_ACCOUNT"
        dup(s.debitCards.map { it.accountId + "\u0000" + it.last4 }) -> "DUP_CARD"
        dup(s.categories.map { it.id }) -> "DUP_CATEGORY"
        dup(s.rawMessages.map { it.id }) -> "DUP_RAW"
        dup(s.aliases.map { it.namespace + "\u0000" + it.alias }) -> "DUP_ALIAS"
        dup(s.parseAttempts.map { it.id.toString() }) -> "DUP_ATTEMPT"
        dup(s.transactions.map { it.id }) -> "DUP_TRANSACTION"
        dup(s.evidence.map { it.rawMessageId }) -> "DUP_EVIDENCE"
        dup(s.overrides.map { it.transactionId + "\u0000" + it.field }) -> "DUP_OVERRIDE"
        dup(s.decisions.map { it.id }) -> "DUP_DECISION"
        dup(s.transferGroups.map { it.id }) -> "DUP_GROUP"
        dup(s.keyEpochs.map { it.epoch.toString() }) -> "DUP_EPOCH"
        else -> null
    }

    private fun accounts(s: BackupSnapshot): String? = s.accounts.firstNotNullOfOrNull { a ->
        when {
            a.label.isBlank() || a.label.length > MAX_LABEL -> "ACCOUNT_LABEL"
            a.last4 != null && !last4.matches(a.last4) -> "ACCOUNT_LAST4"
            a.debitCardLast4 != null -> "ACCOUNT_LEGACY_CARD"
            a.currency != "COP" -> "ACCOUNT_CURRENCY"
            a.openingBalanceMinor < 0 -> "ACCOUNT_OPENING"
            !isDate(a.openingDate) -> "ACCOUNT_DATE"
            runCatching { LocalDateTime.parse(a.openingAt).toLocalDate().toString() == a.openingDate }
                .getOrDefault(false).not() -> "ACCOUNT_ANCHOR"
            else -> null
        }
    }

    private fun debitCards(s: BackupSnapshot): String? = when {
        s.debitCards.any { !last4.matches(it.last4) } -> "CARD_LAST4"
        else -> null
    }

    private fun transactions(s: BackupSnapshot): String? = s.transactions.firstNotNullOfOrNull { t ->
        when {
            t.amountMinor <= 0 -> "TX_AMOUNT"
            !isStoredTime(t.occurredAt) -> "TX_TIME"
            (t.note?.length ?: 0) > MAX_NOTE -> "TX_NOTE"
            t.revision < 1 -> "TX_REVISION"
            else -> null
        }
    }

    private fun references(s: BackupSnapshot): String? {
        val accounts = s.accounts.map { it.id }.toSet()
        val categories = s.categories.map { it.id }.toSet()
        val raws = s.rawMessages.map { it.id }.toSet()
        val txs = s.transactions.map { it.id }.toSet()
        return when {
            s.transactions.any { it.accountId != null && it.accountId !in accounts } -> "REF_ACCOUNT"
            s.debitCards.any { it.accountId !in accounts } -> "REF_CARD"
            s.transactions.any { it.categoryId != null && it.categoryId !in categories } -> "REF_CATEGORY"
            s.aliases.any { it.rawMessageId !in raws } -> "REF_ALIAS"
            s.parseAttempts.any { it.rawMessageId !in raws } -> "REF_ATTEMPT"
            s.evidence.any { it.rawMessageId !in raws || it.transactionId !in txs } -> "REF_EVIDENCE"
            s.overrides.any { it.transactionId !in txs } -> "REF_OVERRIDE"
            else -> null
        }
    }

    /** Equal amounts, distinct owned accounts, matching directions and back references. */
    private fun transfers(s: BackupSnapshot): String? {
        val byId = s.transactions.associateBy { it.id }
        return s.transferGroups.firstNotNullOfOrNull { g ->
            val out = byId[g.outTransactionId]
            val inn = byId[g.inTransactionId]
            when {
                out == null || inn == null -> "TRANSFER_LEG"
                !validTransferTypes(g.state, out.type, inn.type) -> "TRANSFER_TYPE"
                out.amountMinor != inn.amountMinor -> "TRANSFER_AMOUNT"
                out.accountId == null || out.accountId == inn.accountId -> "TRANSFER_ACCOUNTS"
                g.state == TransferState.CONFIRMED && (out.transferGroupId != g.id || inn.transferGroupId != g.id) ->
                    "TRANSFER_LINK"
                else -> null
            }
        }
    }

    private fun validTransferTypes(state: TransferState, out: TxType, inn: TxType): Boolean = when (state) {
        TransferState.CONFIRMED -> out == TxType.TRANSFER_OUT && inn == TxType.TRANSFER_IN
        TransferState.PROPOSED -> out in setOf(TxType.EXPENSE, TxType.TRANSFER_OUT) &&
            inn in setOf(TxType.INCOME, TxType.TRANSFER_IN)
        else -> true
    }

    private fun evidencePrivacy(s: BackupSnapshot): String? = s.rawMessages.firstNotNullOfOrNull { r ->
        val body = r.sanitizedBody ?: return@firstNotNullOfOrNull null
        val safe = when {
            r.sourceKind == CaptureSource.EMAIL -> false
            r.bankId == "bancolombia" -> {
                val again = MessageMasker.sanitize(body)
                again is SanitizationResult.Sanitized && again.body == body
            }
            r.sourceKind == CaptureSource.NOTIFICATION && r.bankId != null ->
                NotificationTransferMasker.isSafeEvidence(r.bankId, body)
            else -> false
        }
        if (safe) null else "UNSANITIZED_EVIDENCE"
    }

    private fun dup(values: List<String>) = values.size != values.toSet().size

    private fun isDate(text: String) = try {
        LocalDate.parse(text)
        true
    } catch (e: DateTimeParseException) {
        false
    }

    private fun isStoredTime(text: String) = try {
        LedgerTime.toStoragePreservingSeconds(LedgerTime.fromStorage(text)) == text
    } catch (e: DateTimeParseException) {
        false
    }
}
