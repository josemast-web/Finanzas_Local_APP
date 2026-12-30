package app.finanzas.domain

import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.RecurringStatus
import java.time.LocalDate
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlannedPaymentsTest {
    private val december = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 10)
    private val allPaid = ServiceBill.entries.associateWith { BillState(done = december.plusMonths(1)) }

    private fun series(
        key: String,
        next: String,
        last: String = "2026-11-15",
        amount: Long = 1_000,
        status: RecurringStatus = RecurringStatus.ACTIVE
    ) = RecurringSeriesEntity(key, key, amount, 30, last, next, status)

    private fun plan(
        rows: List<RecurringSeriesEntity> = emptyList(),
        month: YearMonth = december,
        schedules: Map<ServiceBill, BillState> = allPaid
    ) = PlannedPayments.forMonth(month, today, schedules, rows)

    @Test
    fun servicesStayUntilPaidOrPastTheirGracePeriod() {
        // Water was due on the 5th: five days late, so the reminder already moved to January.
        assertEquals(listOf(ServiceBill.WIFI, ServiceBill.ELECTRICITY), plan(schedules = emptyMap()).map { it.service })
        val paid = mapOf(ServiceBill.WIFI to BillState(done = december))
        assertEquals(listOf(ServiceBill.ELECTRICITY), plan(schedules = paid).map { it.service })
        assertEquals(3, plan(month = december.plusMonths(1), schedules = emptyMap()).size)
    }

    @Test
    fun onlyActiveSeriesWithinGraceCount() {
        val rows = listOf(
            series("GYM", "2026-12-15"),
            series("LATE", "2026-12-07"),
            series("OVER", "2026-12-06"),
            series("SUGGESTED", "2026-12-15", status = RecurringStatus.SUGGESTED),
            series("DISMISSED", "2026-12-15", status = RecurringStatus.DISMISSED),
            series("NEXT", "2027-01-04")
        )
        assertEquals(listOf("LATE", "GYM"), plan(rows).map { it.seriesKey })
        assertEquals(listOf("NEXT", "LATE", "GYM"), plan(rows, december.plusMonths(1)).map { it.seriesKey })
    }

    @Test
    fun aProviderIsNeverCountedAsServiceAndSeries() {
        val open = allPaid + (ServiceBill.WIFI to BillState())
        val tigo = series("TIGO HOGAR", "2026-12-18", amount = 90_000)
        val merged = plan(listOf(tigo), schedules = open).single()
        assertEquals(ServiceBill.WIFI to 90_000L, merged.service to merged.amountMinor)
        assertEquals(19, merged.date.dayOfMonth)
        val typed = MonthlyTime(19, ServiceBill.NOTIFY_TIME, expectedMinor = 80_000)
        val owner = allPaid + (ServiceBill.WIFI to BillState(timing = typed))
        assertEquals(80_000L, plan(listOf(tigo), schedules = owner).single().amountMinor)
        // Already paid this month, or marked as paid by the owner.
        val settled = series("TIGO HOGAR", "2027-01-07", last = "2026-12-08")
        assertTrue(plan(listOf(settled), schedules = open).isEmpty())
        assertTrue(plan(listOf(tigo)).isEmpty())
    }

    @Test
    fun nothingIsProjectedOutsideTheCurrentAndNextMonth() {
        val rows = listOf(series("GYM", "2026-12-15"))
        assertTrue(plan(rows, december.minusMonths(1), emptyMap()).isEmpty())
        assertTrue(plan(rows, december.plusMonths(2), emptyMap()).isEmpty())
    }

    @Test
    fun totalReportsMissingAmountsAndOverflow() {
        val known = PlannedPayment(today, 500)
        val unknown = PlannedPayment(today, null, ServiceBill.WATER)
        assertEquals(PlannedTotal(500, 1), PlannedPayments.total(listOf(known, unknown)))
        assertEquals(PlannedTotal(0, 0), PlannedPayments.total(emptyList()))
        assertNull(PlannedPayments.total(listOf(known, PlannedPayment(today, Long.MAX_VALUE))).knownMinor)
    }
}
