package app.finanzas.domain

import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SheetTurnTest {
    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)

    @Test
    fun onlyTheEarlierSheetMovesInBothDirections() {
        listOf(december to january, january to december).forEach { (from, to) ->
            assertTrue(SheetTurn.turns(december, from, to))
            assertFalse(SheetTurn.turns(january, from, to))
        }
        assertFalse(SheetTurn.turns(december, december, december))
    }

    @Test
    fun earlierSheetLiesOnTopAcrossYears() {
        assertTrue(SheetTurn.depth(december) > SheetTurn.depth(january))
        assertTrue(SheetTurn.depth(december.minusYears(1)) > SheetTurn.depth(december))
    }
}
