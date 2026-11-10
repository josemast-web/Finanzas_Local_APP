package app.finanzas.domain

import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LedgerTimeTest {
    @Test
    fun storageFormatIsFixedAndSortable() {
        assertEquals("2026-10-05T08:05", LedgerTime.toStorage(LocalDateTime.of(2026, 10, 5, 8, 5, 59)))
        val (from, to) = LedgerTime.monthRange(YearMonth.of(2026, 12))
        assertEquals("2026-12-01T00:00", from)
        assertEquals("2027-01-01T00:00", to)
        val inside = LedgerTime.toStorage(LocalDateTime.of(2026, 12, 31, 23, 59))
        assertTrue(inside >= from && inside < to)
    }

    @Test
    fun bankSecondsRoundTripWithoutShiftingMinuteBoundaries() {
        val precise = LocalDateTime.of(2026, 10, 28, 7, 33, 11)
        val stored = LedgerTime.toStoragePreservingSeconds(precise)
        assertEquals("2026-10-28T07:33:11", stored)
        assertEquals(precise, LedgerTime.fromStorage(stored))
        assertEquals("2026-10-28T07:33", LedgerTime.toStoragePreservingSeconds(precise.withSecond(0)))
        val (from, to) = LedgerTime.monthRange(YearMonth.of(2026, 10))
        assertTrue(stored >= from && stored < to)
    }

    @Test
    fun displaysSpanishMonths() {
        assertEquals("octubre 2026", LedgerTime.displayMonth(YearMonth.of(2026, 10)))
        assertEquals("28 oct 2026, 16:56", LedgerTime.display(LocalDateTime.of(2026, 10, 28, 16, 56)))
    }
}
