package app.finanzas.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RouteCodecTest {
    @Test
    fun roundTripsAndFallsBackToHome() {
        val stack = listOf(Route(Dest.PENDING), Route(Dest.DETAIL, "id-1"), Route(Dest.FORM, "id-1", flag = true))
        assertEquals(stack, RouteCodec.decode(RouteCodec.encode(stack)))
        assertEquals(listOf(Route(Dest.HOME)), RouteCodec.decode("garbage"))
    }

    @Test
    fun onlyTheReminderFormCompletesPayroll() {
        val payroll = RouteCodec.decode(RouteCodec.encode(listOf(payrollFormRoute(1_800_000_000_000L)))).single()
        assertTrue(payroll.isPayrollForm())
        assertFalse(Route(Dest.FORM).isPayrollForm())
        assertFalse(Route(Dest.FORM, RAW_PREFIX + "1800000000000:raw-id:INCOME").isPayrollForm())
    }
}
