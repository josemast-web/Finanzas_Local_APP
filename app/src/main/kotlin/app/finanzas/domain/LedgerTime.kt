package app.finanzas.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Stored local times use one fixed text format so string ranges sort correctly. */
object LedgerTime {
    val ZONE: ZoneId = ZoneId.of("America/Bogota")
    const val ZONE_ID = "America/Bogota"
    private val storage = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm", Locale.ROOT)
    private val months = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val weekdays =
        listOf("Lunes", "Martes", "Mi\u00e9rcoles", "Jueves", "Viernes", "S\u00e1bado", "Domingo")
    private val monthNames = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )

    fun toStorage(value: LocalDateTime): String = value.withSecond(0).withNano(0).format(storage)

    fun toStoragePreservingSeconds(value: LocalDateTime): String = if (value.second == 0) {
        toStorage(value)
    } else {
        value.withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    }

    fun fromStorage(value: String): LocalDateTime = LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    fun nowLocal(): LocalDateTime = LocalDateTime.now(ZONE)

    fun fromEpochMillis(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZONE)

    /** [start, end) of a month as storage strings. */
    fun monthRange(month: YearMonth): Pair<String, String> =
        toStorage(month.atDay(1).atStartOfDay()) to toStorage(month.plusMonths(1).atDay(1).atStartOfDay())

    fun display(value: LocalDateTime): String = String.format(
        Locale.ROOT,
        "%d %s %d, %02d:%02d",
        value.dayOfMonth,
        months[value.monthValue - 1],
        value.year,
        value.hour,
        value.minute
    )

    fun displayTime(value: LocalDateTime): String = display(value).substringAfterLast(", ")

    fun displayDate(value: LocalDate): String =
        String.format(Locale.ROOT, "%d %s %d", value.dayOfMonth, months[value.monthValue - 1], value.year)

    /** Day heading, for example "Lunes, 14 dic 2026". */
    fun displayDay(value: LocalDate): String = weekdays[value.dayOfWeek.value - 1] + ", " + displayDate(value)

    fun displayMonth(month: YearMonth): String = "${monthNames[month.monthValue - 1]} ${month.year}"
}
