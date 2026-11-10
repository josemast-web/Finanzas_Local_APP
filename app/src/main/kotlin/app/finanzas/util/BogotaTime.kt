package app.finanzas.util

import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Formats instants as es-CO display text in America/Bogota, independent of the device zone (docs/11). */
object BogotaTime {
    val ZONE: ZoneId = ZoneId.of("America/Bogota")
    private val months = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    fun format(epochMillis: Long): String {
        val t = Instant.ofEpochMilli(epochMillis).atZone(ZONE)
        return String.format(
            Locale.ROOT,
            "%d %s %d, %02d:%02d",
            t.dayOfMonth,
            months[t.monthValue - 1],
            t.year,
            t.hour,
            t.minute
        )
    }
}
