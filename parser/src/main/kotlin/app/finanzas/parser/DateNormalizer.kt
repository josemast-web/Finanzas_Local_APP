package app.finanzas.parser

import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale

object DateNormalizer {
    private val timeShape = Regex("^[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?$")
    private val shortYear = DateTimeFormatterBuilder()
        .appendPattern("dd/MM/")
        .appendValueReduced(ChronoField.YEAR, 2, 2, 2000)
        .appendPattern(" H:mm")
        .optionalStart().appendPattern(":ss").optionalEnd()
        .toFormatter(Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
    private val fullYear = DateTimeFormatterBuilder()
        .appendPattern("dd/MM/uuuu H:mm")
        .optionalStart().appendPattern(":ss").optionalEnd()
        .toFormatter(Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)

    fun parse(date: String, time: String): LocalDateTime? {
        if (date.length !in setOf(8, 10) || !timeShape.matches(time)) return null
        val formatter = if (date.length == 8) shortYear else fullYear
        return try {
            LocalDateTime.parse("$date $time", formatter)
        } catch (_: DateTimeException) {
            null
        }
    }
}
