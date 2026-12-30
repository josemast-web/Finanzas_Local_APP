package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ManualAmountTest {
    @Test
    fun acceptsCoFormats() {
        assertEquals(1_200_000L, ManualAmount.toMinorUnits("12000"))
        assertEquals(1_200_000L, ManualAmount.toMinorUnits("12.000"))
        assertEquals(1_200_050L, ManualAmount.toMinorUnits("12.000,50"))
        assertEquals(1_250L, ManualAmount.toMinorUnits("12,5"))
    }

    @Test
    fun balanceAcceptsZeroWithTheSameStrictRules() {
        assertEquals(0L, ManualAmount.toBalanceMinorUnits("0"))
        assertEquals(0L, ManualAmount.toBalanceMinorUnits("0,00"))
        assertEquals(1_200_050L, ManualAmount.toBalanceMinorUnits("12.000,50"))
        listOf("", " ", "-5", "12,345", "1.2.3", "abc", "92233720368547759").forEach {
            assertNull(ManualAmount.toBalanceMinorUnits(it))
        }
    }

    @Test
    fun rejectsZeroAmbiguousAndOverflow() {
        assertNull(ManualAmount.toMinorUnits("0"))
        assertNull(ManualAmount.toMinorUnits(""))
        assertNull(ManualAmount.toMinorUnits("12,345"))
        assertNull(ManualAmount.toMinorUnits("-5"))
        assertNull(ManualAmount.toMinorUnits("1.2.3"))
        assertNull(ManualAmount.toMinorUnits("92233720368547759"))
        assertNull(ManualAmount.toMinorUnits("9".repeat(40)))
    }
}
