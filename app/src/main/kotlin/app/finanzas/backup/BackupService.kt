package app.finanzas.backup

import androidx.room.withTransaction
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.domain.LedgerTime
import app.finanzas.security.BackupCrypto
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface BackupResult {
    data class Ok(val summary: BackupSummary) : BackupResult

    data class Failed(val error: BackupError, val detail: String = "") : BackupResult
}

sealed interface PreparedRestore {
    /** Validated snapshot held in memory only until the owner confirms (docs/12 F11). */
    data class Ready(val snapshot: BackupSnapshot, val summary: BackupSummary) : PreparedRestore

    data class Failed(val error: BackupError, val detail: String = "") : PreparedRestore
}

/**
 * Encrypted logical backup and validated atomic restore (docs/04). [restoreLock] is shared with
 * capture and ledger repositories so no domain write interleaves with a restore.
 */
class BackupService(
    private val db: FinanzasDatabase,
    private val restoreLock: Mutex,
    private val appVersion: String,
    private val clock: () -> Long = System::currentTimeMillis
) {
    suspend fun snapshot(): BackupSnapshot = db.withTransaction {
        val b = db.backup()
        BackupSnapshot(
            schemaVersion = BackupSnapshot.SCHEMA_VERSION,
            createdAtMs = clock(),
            appVersion = appVersion,
            zoneId = LedgerTime.ZONE_ID,
            currency = "COP",
            accounts = b.accounts(),
            nuPositions = db.nuPositions().all(),
            nuGoals = db.nuPositions().goals(),
            debitCards = b.debitCards(),
            categories = b.categories(),
            rawMessages = b.rawMessages(),
            aliases = b.aliases(),
            parseAttempts = b.parseAttempts(),
            transactions = b.transactions(),
            evidence = b.evidence(),
            overrides = b.overrides(),
            decisions = b.decisions(),
            transferGroups = b.transferGroups(),
            keyEpochs = b.keyEpochs(),
            tags = db.classifications().tags(),
            transactionTags = db.classifications().links(),
            splits = db.classifications().splits(),
            rules = db.automation().rules(),
            rejectedPairs = db.automation().rejections(),
            budgets = db.planning().budgets(),
            recurringSeries = db.planning().series(),
            statementImports = db.planning().statements(),
            statementProfiles = db.planning().profiles()
        )
    }

    /** Success is reported only after the stream closed without error. */
    suspend fun export(passphrase: CharArray, open: () -> OutputStream?): BackupResult {
        if (passphrase.size !in MIN_PASSPHRASE..MAX_PASSPHRASE) return BackupResult.Failed(BackupError.WEAK_PASSPHRASE)
        val snapshot = snapshot()
        val plain = BackupCodec.encode(snapshot)
        return try {
            if (plain.size > BackupCrypto.MAX_PLAINTEXT_BYTES) return BackupResult.Failed(BackupError.FILE_TOO_LARGE)
            val sealed = withContext(Dispatchers.Default) { BackupCrypto.encrypt(plain, passphrase) }
            withContext(Dispatchers.IO) {
                (open() ?: throw IOException("NO_STREAM")).use { it.write(sealed) }
            }
            BackupResult.Ok(snapshot.summary())
        } catch (e: IOException) {
            BackupResult.Failed(BackupError.WRITE_FAILED)
        } finally {
            plain.fill(0)
        }
    }

    /** Bounded read, authenticate/decrypt, strict decode and full validation; no live writes. */
    suspend fun prepare(passphrase: CharArray, open: () -> InputStream?): PreparedRestore {
        val data = when (val read = read(open)) {
            is ReadResult.Failed -> return PreparedRestore.Failed(read.error)
            is ReadResult.Ok -> read.bytes
        }
        val plain = decrypt(data, passphrase) ?: return PreparedRestore.Failed(BackupError.DECRYPT_FAILED)
        val decoded = try {
            BackupCodec.decode(plain)
        } finally {
            plain.fill(0)
        }
        return when (decoded) {
            is DecodeResult.Failed -> PreparedRestore.Failed(decoded.error, decoded.detail)
            is DecodeResult.Ok -> BackupValidator.validate(decoded.snapshot)
                ?.let { PreparedRestore.Failed(BackupError.INVALID_CONTENT, it) }
                ?: PreparedRestore.Ready(decoded.snapshot, decoded.snapshot.summary())
        }
    }

    private sealed interface ReadResult {
        class Ok(val bytes: ByteArray) : ReadResult

        data class Failed(val error: BackupError) : ReadResult
    }

    private suspend fun read(open: () -> InputStream?): ReadResult = try {
        val bytes = withContext(Dispatchers.IO) { (open() ?: throw IOException("NO_STREAM")).use { readBounded(it) } }
        bytes?.let { ReadResult.Ok(it) } ?: ReadResult.Failed(BackupError.FILE_TOO_LARGE)
    } catch (e: IOException) {
        ReadResult.Failed(BackupError.READ_FAILED)
    }

    /** Wrong passphrase, tamper, truncation and header errors all map to DECRYPT_FAILED. */
    private suspend fun decrypt(data: ByteArray, passphrase: CharArray): ByteArray? = try {
        withContext(Dispatchers.Default) { BackupCrypto.decrypt(data, passphrase) }
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    /**
     * Replaces all domain tables in one transaction (docs/04 step 7). A failure rolls back and the
     * prior ledger stays. Restored key epochs are inactive: this install creates a new epoch.
     */
    suspend fun apply(snapshot: BackupSnapshot): BackupResult = restoreLock.withLock {
        BackupValidator.validate(snapshot)?.let { return@withLock BackupResult.Failed(BackupError.INVALID_CONTENT, it) }
        try {
            db.withTransaction {
                val b = db.backup()
                val classification = db.classifications()
                val planning = db.planning()
                planning.clearBudgets()
                db.nuPositions().clear()
                db.nuPositions().clearGoals()
                planning.clearSeries()
                planning.clearStatements()
                planning.clearProfiles()
                classification.clearAllLinks()
                classification.clearAllSplits()
                classification.clearTags()
                db.automation().clearRules()
                db.automation().clearRejections()
                b.clearOverrides()
                b.clearDecisions()
                b.clearEvidence()
                b.clearTransferGroups()
                b.clearParseAttempts()
                b.clearAliases()
                b.clearTransactions()
                b.clearRawMessages()
                b.clearCategories()
                b.clearDebitCards()
                b.clearAccounts()
                b.clearKeyEpochs()
                b.insertAccounts(snapshot.accounts)
                b.insertDebitCards(snapshot.debitCards)
                b.insertCategories(snapshot.categories.filter { it.parentId == null })
                b.insertCategories(snapshot.categories.filter { it.parentId != null })
                restorePlanning(snapshot)
                b.insertRawMessages(snapshot.rawMessages)
                b.insertAliases(snapshot.aliases)
                b.insertParseAttempts(snapshot.parseAttempts)
                b.insertTransactions(snapshot.transactions)
                classification.insertTags(snapshot.tags)
                classification.insertLinks(snapshot.transactionTags)
                classification.insertSplits(snapshot.splits)
                snapshot.rules.forEach { db.automation().saveRule(it) }
                snapshot.rejectedPairs.forEach { db.automation().reject(it) }
                b.insertEvidence(snapshot.evidence)
                b.insertOverrides(snapshot.overrides)
                b.insertDecisions(snapshot.decisions)
                b.insertTransferGroups(snapshot.transferGroups)
                b.insertKeyEpochs(snapshot.keyEpochs.map { it.copy(active = false) })
                // Post-restore check inside the transaction: counts must match (docs/04 step 8).
                check(b.transactions().size == snapshot.transactions.size) { "COUNT_MISMATCH" }
                check(db.nuPositions().all().size == snapshot.nuPositions.size) { "COUNT_MISMATCH" }
            }
            BackupResult.Ok(snapshot.summary())
        } catch (e: android.database.SQLException) {
            BackupResult.Failed(BackupError.RESTORE_FAILED)
        } catch (e: IllegalStateException) {
            BackupResult.Failed(BackupError.RESTORE_FAILED)
        }
    }

    private suspend fun restorePlanning(snapshot: BackupSnapshot) {
        val planning = db.planning()
        db.nuPositions().insert(snapshot.nuPositions)
        db.nuPositions().saveGoals(snapshot.nuGoals)
        snapshot.budgets.forEach { planning.saveBudget(it) }
        snapshot.recurringSeries.forEach { planning.saveSeries(it) }
        snapshot.statementImports.forEach { check(planning.insertStatement(it) != -1L) }
        snapshot.statementProfiles.forEach { planning.saveProfile(it) }
    }

    companion object {
        const val MIN_PASSPHRASE = 16
        const val MAX_PASSPHRASE = 1024
        private const val TAG_BYTES = 16
        private const val MAX_FILE = BackupCrypto.MAX_PLAINTEXT_BYTES + BackupCrypto.HEADER_BYTES + TAG_BYTES

        /** Reads at most the permitted size before allocating more (docs/04). Null when too large. */
        fun readBounded(input: InputStream, limit: Int = MAX_FILE): ByteArray? {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > limit) return null
                out.write(buffer, 0, n)
            }
            return out.toByteArray()
        }

        private const val BUFFER = 64 * 1024
    }
}
