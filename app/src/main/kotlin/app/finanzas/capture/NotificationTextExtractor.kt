package app.finanzas.capture

import android.app.Notification
import android.os.Bundle

/** Reads visible notification text in memory. The pipeline decides what is safe to persist. */
object NotificationTextExtractor {
    private const val MAX_BODY = 16_000

    /** Keep title and body together when a template needs both; each candidate stays in memory. */
    fun extractCandidates(extras: Bundle?): List<String> {
        if (extras == null) return emptyList()
        val title = runCatching { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() }.getOrNull()
        val bodies = listOf(
            { extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() },
            { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() },
            { extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") },
            { messageText(extras) },
            { extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() }
        ).mapNotNull { read -> runCatching { read() }.getOrNull()?.takeIf(String::isNotBlank) }
        val combined = title?.takeIf(String::isNotBlank)?.let { heading ->
            bodies.map { body -> "$heading\n$body" }
        }.orEmpty()
        return (combined + bodies + listOfNotNull(title?.takeIf(String::isNotBlank)))
            .distinct().map { it.take(MAX_BODY + 1) }
    }

    fun extract(extras: Bundle?): String? {
        if (extras == null) return null
        val candidates = sequenceOf(
            { extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() },
            { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() },
            { extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") },
            { messageText(extras) },
            { extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() },
            { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() }
        )
        return candidates.mapNotNull { read -> runCatching { read() }.getOrNull() }
            .firstOrNull { it.isNotBlank() }
            ?.take(MAX_BODY + 1)
    }

    @Suppress("DEPRECATION")
    private fun messageText(extras: Bundle): String? = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        ?.mapNotNull { (it as? Bundle)?.getCharSequence("text")?.toString() }
        ?.filter { it.isNotBlank() }
        ?.joinToString("\n")
}
