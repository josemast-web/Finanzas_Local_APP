package app.finanzas.domain

import app.finanzas.parser.TxType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AccountBalanceTest {
    @Test
    fun oldAndSameMomentExpensesStayInHistoryButDoNotChangeCurrentBalance() {
        val movements = listOf(
            TimedMovement("2026-09-26T14:59:00", TxType.EXPENSE, 2_850_000),
            TimedMovement("2026-11-09T12:30:00", TxType.EXPENSE, 1_000_000),
            TimedMovement("2026-11-09T12:31:00", TxType.EXPENSE, 250_000),
            TimedMovement("2026-11-09T12:32:00", TxType.INCOME, 500_000)
        )
        assertEquals(10_250_000, AccountBalance.estimate(10_000_000, "2026-11-09T12:30:00", movements))
    }

    @Test
    fun invalidAnchorOrTimeDoesNotShowAnEstimatedBalance() {
        assertNull(AccountBalance.estimate(0, "invalid", emptyList()))
        assertNull(AccountBalance.estimate(0, "2026-11-09T12:30", listOf(TimedMovement("bad", TxType.EXPENSE, 1))))
    }

    @Test
    fun portfolioTotalDoesNotInventMissingOrOverflowedAccountBalances() {
        assertEquals(600_000L, AccountBalance.total(listOf(400_000, 200_000)))
        assertNull(AccountBalance.total(listOf(400_000, null)))
        assertNull(AccountBalance.total(listOf(Long.MAX_VALUE, 1)))
    }
}
