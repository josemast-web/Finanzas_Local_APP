package app.finanzas.domain

import app.finanzas.data.db.TimeBasis
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale

internal data class EmailTime(
    val occurredAt: LocalDateTime,
    val sourceMs: Long,
    val basis: TimeBasis,
    val dayOnly: Boolean,
    val sameSourceDay: Boolean
) {
    companion object {
        private val supportedYears = 2000..2099
        private val fullTime = formatter("dd/MM/uuuu HH:mm[:ss]")
        private val shortTime = DateTimeFormatterBuilder().appendPattern("dd/MM/")
            .appendValueReduced(ChronoField.YEAR, 2, 2, 2000)
            .appendPattern(" HH:mm[:ss]").toFormatter(Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
        private val dateOnly = formatter("dd/MM/uuuu")
        private val xoomTime = formatter("MMM d, uuuu, h:mm a")
        private val xoomOffsets = mapOf("EDT" to ZoneOffset.ofHours(-4), "EST" to ZoneOffset.ofHours(-5))

        fun parse(source: String?, bank: String?, kind: EmailKind): EmailTime? {
            val event = source?.let { parseTime { OffsetDateTime.parse(it) } } ?: return null
            val local = event.atZoneSameInstant(LedgerTime.ZONE).toLocalDateTime()
            if (local.year !in supportedYears) return null
            val millis = event.toInstant().toEpochMilli()
            return if (bank.isNullOrBlank()) {
                EmailTime(local, millis, TimeBasis.SOURCE_FALLBACK, true, false)
            } else {
                bankTime(bank, kind, local, millis)
            }
        }

        private fun bankTime(bank: String, kind: EmailKind, local: LocalDateTime, millis: Long): EmailTime? {
            val time = parseTime { LocalDateTime.parse(bank, fullTime) }
                ?: parseTime { LocalDateTime.parse(bank, shortTime) }
                ?: if (kind == EmailKind.XOOM) xoom(bank) else null
            if (time != null) {
                return time.takeIf { it.year in supportedYears }
                    ?.let { EmailTime(it, millis, TimeBasis.BANK_TEXT, false, true) }
            }
            val day = parseTime { LocalDate.parse(bank, dateOnly) }
                ?.takeIf { it.year in supportedYears } ?: return null
            val sameDay = local.toLocalDate() == day
            return EmailTime(
                if (sameDay) local else day.atStartOfDay(),
                millis,
                TimeBasis.SOURCE_FALLBACK,
                true,
                sameDay
            )
        }

        private fun xoom(value: String): LocalDateTime? {
            val offset = xoomOffsets[value.substringAfterLast(' ')] ?: return null
            return parseTime {
                LocalDateTime.parse(value.substringBeforeLast(' '), xoomTime)
                    .atOffset(offset).atZoneSameInstant(LedgerTime.ZONE).toLocalDateTime()
            }
        }

        private fun formatter(pattern: String): DateTimeFormatter =
            DateTimeFormatter.ofPattern(pattern, Locale.US).withResolverStyle(ResolverStyle.STRICT)

        private inline fun <T> parseTime(parse: () -> T): T? = try {
            parse()
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
