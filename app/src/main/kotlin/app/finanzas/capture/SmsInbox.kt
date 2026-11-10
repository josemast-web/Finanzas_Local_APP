package app.finanzas.capture

import android.content.Context
import android.database.Cursor
import android.provider.Telephony

/** One inbox row, held in memory only. */
internal class InboxRow(
    val sender: String?,
    val body: String?,
    val receivedMs: Long,
    val sentMs: Long,
    val subscriptionId: Int
)

data class InboxSummary(val count: Int, val oldestMs: Long?, val newestMs: Long?)

internal class InboxUnavailableException : IllegalStateException("SMS_PROVIDER_UNAVAILABLE")

/**
 * Thin access to the SMS inbox provider. The enrolled-sender filter is pushed into the query
 * so unrelated personal SMS bodies are not read; rows are re-checked in Kotlin because address
 * formats vary by device. Providers that reject the filter or aggregates fall back to a
 * date-only query. SecurityException always propagates to the caller.
 */
internal class SmsInbox(private val context: Context) {

    /** Count and date range without reading any body. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun summary(sinceMs: Long, keys: Set<String>): InboxSummary = try {
        open(AGGREGATE, sinceMs, keys, filtered = true).use { c ->
            val count = if (c.moveToFirst()) c.getInt(0) else 0
            if (count == 0) InboxSummary(0, null, null) else InboxSummary(count, c.getLong(1), c.getLong(2))
        }
    } catch (e: SecurityException) {
        throw e
    } catch (e: RuntimeException) {
        scanSummary(sinceMs, keys)
    }

    /** Streams enrolled rows oldest first. */
    suspend fun forEachRow(sinceMs: Long, keys: Set<String>, block: suspend (InboxRow) -> Unit) {
        openWithFallback(ROWS, sinceMs, keys).use { c ->
            while (c.moveToNext()) {
                val sender = c.getString(0)
                val key = SourceRules.normalizeSmsSender(sender)
                if (key == null || key !in keys) continue
                val row = InboxRow(
                    sender,
                    c.getString(COL_BODY),
                    c.getLong(COL_DATE),
                    c.getLong(COL_SENT),
                    c.getInt(COL_SUB)
                )
                block(row)
            }
        }
    }

    /** Sender counts for discovery; only addresses are read. */
    fun senderCounts(sinceMs: Long): Map<String, Int> =
        open(arrayOf(Telephony.Sms.ADDRESS), sinceMs, emptySet(), filtered = false).use { c ->
            val counts = mutableMapOf<String, Int>()
            while (c.moveToNext()) {
                val key = SourceRules.normalizeSmsSender(c.getString(0)) ?: continue
                counts[key] = (counts[key] ?: 0) + 1
            }
            counts
        }

    private fun scanSummary(sinceMs: Long, keys: Set<String>): InboxSummary =
        open(arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE), sinceMs, keys, filtered = false).use { c ->
            var count = 0
            var oldest: Long? = null
            var newest: Long? = null
            while (c.moveToNext()) {
                val key = SourceRules.normalizeSmsSender(c.getString(0))
                if (key == null || key !in keys) continue
                val date = c.getLong(1)
                count++
                oldest = oldest?.coerceAtMost(date) ?: date
                newest = newest?.coerceAtLeast(date) ?: date
            }
            InboxSummary(count, oldest, newest)
        }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun openWithFallback(projection: Array<String>, sinceMs: Long, keys: Set<String>): Cursor = try {
        open(projection, sinceMs, keys, filtered = true)
    } catch (e: SecurityException) {
        throw e
    } catch (e: RuntimeException) {
        open(projection, sinceMs, keys, filtered = false)
    }

    private fun open(projection: Array<String>, sinceMs: Long, keys: Set<String>, filtered: Boolean): Cursor {
        val useFilter = filtered && keys.isNotEmpty()
        val selection = if (useFilter) {
            "${Telephony.Sms.DATE} >= ? AND UPPER(REPLACE(${Telephony.Sms.ADDRESS}, ' ', '')) IN (" +
                keys.joinToString(",") { "?" } + ")"
        } else {
            "${Telephony.Sms.DATE} >= ?"
        }
        val args = if (useFilter) arrayOf(sinceMs.toString()) + keys.toTypedArray() else arrayOf(sinceMs.toString())
        return context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            args,
            "${Telephony.Sms.DATE} ASC"
        ) ?: throw InboxUnavailableException()
    }

    private companion object {
        const val COL_BODY = 1
        const val COL_DATE = 2
        const val COL_SENT = 3
        const val COL_SUB = 4
        val AGGREGATE = arrayOf("COUNT(*)", "MIN(${Telephony.Sms.DATE})", "MAX(${Telephony.Sms.DATE})")
        val ROWS = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT,
            Telephony.Sms.SUBSCRIPTION_ID
        )
    }
}
