package app.finanzas.domain

import app.finanzas.parser.ManualAmount
import app.finanzas.parser.TxType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class MoneyTest {
    @Test
    fun formatsEsCoWithMinorDigitsOnlyWhenNonzero() {
        assertEquals("$ 0", Money.format(0))
        assertEquals("$ 1.234.567", Money.format(123_456_700))
        assertEquals("$ 1.234.567,50", Money.format(123_456_750))
        assertEquals("$ 12,05", Money.format(1_205))
        assertEquals("$ 92.233.720.368.547.758,07", Money.format(Long.MAX_VALUE))
    }

    @Test
    fun signComesFromType() {
        assertEquals("-$ 12.000", Money.signed(TxType.EXPENSE, 1_200_000))
        assertEquals("+$ 12.000", Money.signed(TxType.INCOME, 1_200_000))
        assertEquals("+$ 12.000", Money.signed(TxType.REFUND, 1_200_000))
        assertEquals("$ 12.000", Money.signed(TxType.TRANSFER_OUT, 1_200_000))
        assertEquals("$ 12.000", Money.signed(TxType.TRANSFER_IN, 1_200_000))
        assertEquals("$ 12.000", Money.signed(TxType.ADJUSTMENT, 1_200_000))
    }

    @Test
    fun editableRoundTripsThroughManualAmount() {
        listOf(1L, 99L, 100L, 1_200_050L, 123_456_700L).forEach { minor ->
            assertEquals(minor, ManualAmount.toMinorUnits(Money.editable(minor)))
        }
    }

    @Test
    fun rejectsNegative() {
        assertThrows(IllegalArgumentException::class.java) { Money.format(-1) }
    }
}
