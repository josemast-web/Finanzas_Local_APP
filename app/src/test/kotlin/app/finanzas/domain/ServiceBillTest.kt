package app.finanzas.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ServiceBillTest {
    private val december = YearMonth.of(2026, 12)
    private val january = december.plusMonths(1)
    private val empty = BillState()

    @Test
    fun ownerDatesAndTimes() {
        val now = LocalDateTime.of(2026, 12, 30, 9, 0)
        assertEquals(january.atDay(5).atTime(10, 0), ServiceBill.WATER.nextAlarm(now))
        assertEquals(january.atDay(19).atTime(10, 0), ServiceBill.WIFI.nextAlarm(now))
        assertEquals(january.atDay(25).atTime(10, 0), ServiceBill.ELECTRICITY.nextAlarm(now))
    }

    @Test
    fun onlyOncePerServiceAndMonthFromTen() {
        for (service in ServiceBill.entries) {
            val bill = service.due(december)
            val atTen = bill.date.atTime(10, 0)
            assertNull(service.toNotify(atTen.minusNanos(1), empty))
            assertEquals(atTen, service.nextAlarm(atTen.minusMinutes(1)))
            assertEquals(bill, service.toNotify(atTen, empty))
            assertNull(service.toNotify(atTen, BillState(sent = december)))
            assertNull(service.toNotify(atTen, BillState(done = december)))
            assertEquals(atTen.plusMonths(1), service.nextAlarm(atTen))
            assertEquals(service.due(january), service.toNotify(atTen.plusMonths(1), BillState(december, december)))
        }
    }

    @Test
    fun missedAlarmRetriesOnlyThroughThreeDays() {
        for (year in listOf(2027, 2028)) {
            val service = ServiceBill.ELECTRICITY
            val month = YearMonth.of(year, 2)
            val bill = service.due(month)
            val last = month.atDay(28).atTime(23, 59)
            assertEquals(bill, service.toNotify(last, empty))
            assertNull(service.toNotify(last.plusMinutes(1), empty))
            assertEquals(month.plusMonths(1).atDay(25).atTime(10, 0), service.nextAlarm(last))
        }
    }

    @Test
    fun upcomingIncludesDueAndUnansweredButNeverInventsAPayment() {
        val water = ServiceBill.WATER
        val due = december.atDay(5)
        assertEquals(due, water.upcoming(due.minusDays(1), empty).date)
        assertEquals(due, water.upcoming(due.plusDays(1), BillState(sent = december)).date)
        assertEquals(january.atDay(5), water.upcoming(due, BillState(done = december)).date)
        assertEquals(january.atDay(5), water.upcoming(due.plusDays(4), empty).date)
        assertEquals(december.atDay(19), ServiceBill.WIFI.upcoming(due, empty).date)
        assertNull(water.toNotify(LocalDate.of(2026, 12, 5).atTime(12, 0), BillState(sent = january)))
    }
}
