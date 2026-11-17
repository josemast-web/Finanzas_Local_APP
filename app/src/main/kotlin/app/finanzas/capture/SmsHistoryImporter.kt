package app.finanzas.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import app.finanzas.data.DiagnosticsRepository
import app.finanzas.data.SourceRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class SmsSenderCandidate(val key: String, val count: Int)

data class SmsHistoryPreview(
    val count: Int,
    val oldestMs: Long?,
    val newestMs: Long?,
    val cutoffMs: Long,
    val sourceKeys: Set<String>,
    val months: Int = SmsHistoryImporter.HISTORY_MAX_MONTHS
)

data class SmsHistoryImportResult(
    val processed: Int,
    val pending: Int,
    val duplicates: Int,
    val metadataOnly: Int,
    val discarded: Int,
    val confirmed: Int = 0
)

sealed interface SmsHistoryResult<out T> {
    data class Ok<T>(val value: T) : SmsHistoryResult<T>
    data class Failed(val code: String) : SmsHistoryResult<Nothing>
}

/**
 * Reads only the SMS inbox, at most [HISTORY_MAX_MONTHS] back, and sends enrolled rows through
 * the live capture pipeline. Per-account opening dates are applied after account resolution.
 * After a first import, [catchUp] silently re-reads a short overlapping window so SMS missed
 * while the process was stopped are recovered; event identity prevents duplicates.
 */
class SmsHistoryImporter(
    context: Context,
    private val sources: SourceRepository,
    private val recorder: CaptureRecorder,
    private val diagnostics: DiagnosticsRepository,
    private val reclassifier: PendingReclassifier,
    private val afterImport: suspend () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val inbox = SmsInbox(appContext)

    suspend fun discover(): SmsHistoryResult<List<SmsSenderCandidate>> = guarded {
        inbox.senderCounts(cutoffMs(HISTORY_MAX_MONTHS))
            .filterKeys(SourceRules::isStorableSmsCandidate)
            .entries.sortedByDescending { it.value }.take(SourceRules.MAX_CANDIDATES)
            .map { SmsSenderCandidate(it.key, it.value) }
    }

    suspend fun preview(months: Int = HISTORY_MAX_MONTHS): SmsHistoryResult<SmsHistoryPreview> {
        val window = months.coerceIn(1, HISTORY_MAX_MONTHS)
        val keys = enrolledKeys()
        if (keys.isEmpty()) return SmsHistoryResult.Failed("NO_SMS_SOURCES")
        val cutoff = cutoffMs(window)
        val result = guarded {
            val summary = inbox.summary(cutoff, keys)
            SmsHistoryPreview(summary.count, summary.oldestMs, summary.newestMs, cutoff, keys, window)
        }
        return if (result is SmsHistoryResult.Ok && result.value.count > MAX_IMPORT) {
            SmsHistoryResult.Failed("TOO_MANY_SMS")
        } else {
            result
        }
    }

    suspend fun import(preview: SmsHistoryPreview): SmsHistoryResult<SmsHistoryImportResult> {
        // New SMS after the preview are fine (import is idempotent); a changed window or source set is not.
        if (preview.cutoffMs != cutoffMs(preview.months) || preview.sourceKeys != enrolledKeys()) {
            return SmsHistoryResult.Failed("PREVIEW_STALE")
        }
        val startedMs = System.currentTimeMillis()
        val result = guarded { process(preview.cutoffMs, preview.sourceKeys) }
        if (result is SmsHistoryResult.Ok) diagnostics.recordHistoryScan(startedMs)
        reclassifyPending()
        if (result is SmsHistoryResult.Ok) afterImport()
        return result
    }

    /**
     * Silent catch-up: from min(last scan, now - overlap) but never before the 6-month window.
     * Runs only after a first explicit import, so the owner always sees one preview first.
     */
    suspend fun catchUp(nowMs: Long = System.currentTimeMillis()): SmsHistoryResult<SmsHistoryImportResult> {
        reclassifyPending()
        val last = diagnostics.lastHistoryScanMs() ?: return SmsHistoryResult.Failed("NO_BASELINE")
        val keys = enrolledKeys()
        if (keys.isEmpty()) return SmsHistoryResult.Failed("NO_SMS_SOURCES")
        val start = maxOf(minOf(last, nowMs - CATCH_UP_OVERLAP_MS), cutoffMs(HISTORY_MAX_MONTHS))
        val result = guarded { process(start, keys) }
        if (result is SmsHistoryResult.Ok) {
            diagnostics.recordHistoryScan(nowMs)
            if (result.value.processed > result.value.duplicates) afterImport()
        }
        return result
    }

    suspend fun fillMerchants(): SmsHistoryResult<Int> {
        val preview = preview(HISTORY_MAX_MONTHS)
        if (preview is SmsHistoryResult.Failed) return preview
        val scan = (preview as SmsHistoryResult.Ok).value
        return guarded {
            var filled = 0
            var scanned = 0
            inbox.forEachRow(scan.cutoffMs, scan.sourceKeys) { row ->
                if (++scanned <= MAX_IMPORT) {
                    filled +=
                        recorder.fillMerchant(
                            row.sender,
                            row.body?.take(MAX_BODY + 1),
                            row.sentMs.takeIf { it > 0 } ?: row.receivedMs,
                            row.subscriptionId.toString()
                        )
                }
            }
            filled
        }
    }

    /** On-demand review list of enrolled-sender SMS that look like money but matched no template. */
    suspend fun unrecognized(months: Int = HISTORY_MAX_MONTHS): SmsHistoryResult<List<UnrecognizedSms>> {
        val keys = enrolledKeys()
        if (keys.isEmpty()) return SmsHistoryResult.Failed("NO_SMS_SOURCES")
        return guarded {
            val found = ArrayDeque<UnrecognizedSms>()
            inbox.forEachRow(cutoffMs(months.coerceIn(1, HISTORY_MAX_MONTHS)), keys) { row ->
                val body = row.body?.take(MAX_BODY + 1)
                if (body != null && UnrecognizedSmsFilter.accept(body)) {
                    found.addFirst(UnrecognizedSms(row.receivedMs, UnrecognizedSmsFilter.mask(body)))
                    if (found.size > UnrecognizedSmsFilter.MAX_ITEMS) found.removeLast()
                }
            }
            found.toList()
        }
    }

    private suspend fun process(sinceMs: Long, keys: Set<String>): SmsHistoryImportResult {
        val tally = Tally()
        inbox.forEachRow(sinceMs, keys) { row ->
            val sent = row.sentMs.takeIf { it > 0 } ?: row.receivedMs
            tally.add(
                recorder.onSms(
                    row.sender,
                    row.body?.take(MAX_BODY + 1),
                    sent,
                    System.currentTimeMillis(),
                    row.subscriptionId.toString(),
                    imported = true
                )
            )
        }
        return tally.result()
    }

    private class Tally {
        var processed = 0
        private val counts = mutableMapOf<IngestOutcome, Int>()

        fun add(outcome: IngestOutcome) {
            processed++
            counts[outcome] = (counts[outcome] ?: 0) + 1
        }

        fun result() = SmsHistoryImportResult(
            processed = processed,
            pending = counts[IngestOutcome.STORED_PENDING] ?: 0,
            duplicates = counts[IngestOutcome.DUPLICATE] ?: 0,
            metadataOnly = counts[IngestOutcome.STORED_METADATA] ?: 0,
            discarded = counts[IngestOutcome.DISCARDED_OTP] ?: 0,
            confirmed = counts[IngestOutcome.STORED_CONFIRMED] ?: 0
        )
    }

    /** Re-applies current owner rules to untouched Pending captures; never reads the inbox. */
    suspend fun reclassifyPending(): Int = reclassifier.run(sources.state.first().enrolled)

    private fun canRead(): Boolean = ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED

    private suspend fun enrolledKeys(): Set<String> = sources.state.first().enrolled
        .filter { it.route == CaptureRoute.SMS }.map { it.key }.toSet()

    /** Start of the day [months] calendar months ago in Bogota. */
    private fun cutoffMs(months: Int): Long {
        val zone = ZoneId.of("America/Bogota")
        return LocalDate.now(zone).minusMonths(months.toLong())
            .atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /** Permission check, IO dispatch and provider failures mapped to codes; exception text is never kept. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun <T> guarded(block: suspend () -> T): SmsHistoryResult<T> {
        if (!canRead()) return SmsHistoryResult.Failed("READ_SMS_DENIED")
        return withContext(Dispatchers.IO) {
            try {
                SmsHistoryResult.Ok(block())
            } catch (e: SecurityException) {
                SmsHistoryResult.Failed("READ_SMS_DENIED")
            } catch (e: CancellationException) {
                throw e
            } catch (e: InboxUnavailableException) {
                SmsHistoryResult.Failed("SMS_PROVIDER_UNAVAILABLE")
            } catch (e: RuntimeException) {
                SmsHistoryResult.Failed("SMS_PROVIDER_ERROR")
            }
        }
    }

    companion object {
        const val HISTORY_MAX_MONTHS = 6
        private const val MAX_BODY = 16_000
        private const val MAX_IMPORT = 3_000
        private const val CATCH_UP_OVERLAP_MS = 3L * 24 * 60 * 60 * 1000
    }
}
