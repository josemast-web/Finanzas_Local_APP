package app.finanzas.util

import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BogotaTimeTest {
    @Test
    fun formatsInBogotaIndependentOfDeviceZone() {
        val instant = Instant.parse("2026-10-28T21:56:00Z").toEpochMilli()
        assertEquals("28 oct 2026, 16:56", BogotaTime.format(instant))
    }

    @Test
    fun handlesDayBoundary() {
        val instant = Instant.parse("2026-01-01T03:05:00Z").toEpochMilli()
        assertEquals("31 dic 2025, 22:05", BogotaTime.format(instant))
    }
}
