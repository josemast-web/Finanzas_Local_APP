package app.finanzas.capture

import app.finanzas.data.DiagnosticsRepository
import app.finanzas.data.SourceRepository
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode

/**
 * Capture entry point. Original bodies stay in memory: they are passed to the pipeline and
 * never reach logs, saved UI state, WorkManager or diagnostics (CLAUDE.md, docs/03).
 */
class CaptureRecorder(
    private val sources: SourceRepository,
    private val diagnostics: DiagnosticsRepository,
    private val pipeline: IngestionPipeline
) {
    suspend fun onSms(
        rawSender: String?,
        body: String?,
        sourceTimeMs: Long?,
        captureTimeMs: Long,
        scope: String,
        imported: Boolean = false
    ): IngestOutcome {
        val key = SourceRules.normalizeSmsSender(rawSender)
        val enrolled = key?.let { sources.classify(CaptureRoute.SMS, it) }
        if (!imported) {
            diagnostics.recordCapture(
                CaptureRoute.SMS,
                enrolled != null,
                captureTimeMs,
                sourceTimeMs,
                contentPresent = null
            )
            AppLog.debug(
                if (enrolled != null) DiagnosticCode.CAPTURE_SMS_OBSERVED else DiagnosticCode.SOURCE_NOT_ENROLLED
            )
        }
        if (key == null) return IngestOutcome.IGNORED
        val input = CaptureInput(
            route = CaptureRoute.SMS,
            senderKey = key,
            body = body,
            sourceTimeMs = sourceTimeMs ?: captureTimeMs,
            captureTimeMs = captureTimeMs,
            native = CaptureNative("", scope, imported)
        )
        val outcome = pipeline.ingest(input, enrolled)
        record(outcome)
        return outcome
    }

    suspend fun fillMerchant(sender: String?, body: String?, sentMs: Long, scope: String): Int {
        val key = SourceRules.normalizeSmsSender(sender) ?: return 0
        val source = sources.classify(CaptureRoute.SMS, key) ?: return 0
        return pipeline.fillMerchant(
            CaptureInput(
                CaptureRoute.SMS,
                key,
                body,
                sentMs,
                System.currentTimeMillis(),
                CaptureNative("", scope, true)
            ),
            source
        )
    }

    suspend fun onNotification(packageName: String, text: String?, postTimeMs: Long, captureTimeMs: Long, key: String) {
        onNotification(packageName, listOfNotNull(text), postTimeMs, captureTimeMs, key)
    }

    suspend fun onNotification(
        packageName: String,
        texts: List<String>,
        postTimeMs: Long,
        captureTimeMs: Long,
        key: String
    ) {
        if (!SourceRules.isValidPackage(packageName)) return
        val enrolled = sources.classify(CaptureRoute.NOTIFICATION, packageName)
        diagnostics.recordCapture(
            CaptureRoute.NOTIFICATION,
            enrolled != null,
            captureTimeMs,
            postTimeMs,
            texts.isNotEmpty()
        )
        // Notifications from unenrolled apps are never processed (no bank-template guessing on arbitrary apps).
        if (enrolled == null) return
        AppLog.debug(DiagnosticCode.CAPTURE_NOTIFICATION_OBSERVED)
        val input = CaptureInput(
            route = CaptureRoute.NOTIFICATION,
            senderKey = packageName,
            body = texts.firstOrNull(),
            sourceTimeMs = postTimeMs,
            captureTimeMs = captureTimeMs,
            native = CaptureNative(key, ""),
            bodyCandidates = texts
        )
        record(pipeline.ingest(input, enrolled))
    }

    suspend fun onListenerState(connected: Boolean, atMs: Long) {
        diagnostics.recordListener(connected, atMs)
        AppLog.debug(if (connected) DiagnosticCode.LISTENER_CONNECTED else DiagnosticCode.LISTENER_DISCONNECTED)
    }

    private suspend fun record(outcome: IngestOutcome) {
        diagnostics.recordOutcome(outcome)
    }
}
