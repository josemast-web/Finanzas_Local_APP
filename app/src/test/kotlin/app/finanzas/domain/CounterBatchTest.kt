package app.finanzas.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CounterBatchTest {
    @Test
    fun persistsOnlyFullBatchesWithoutLosingCounts() {
        val batch = CounterBatch(3)
        assertEquals(listOf(0, 0, 3, 0, 0, 3, 0), List(7) { batch.add() })
    }

    @Test
    fun sizeOnePersistsEveryIncrement() {
        val batch = CounterBatch(1)
        assertEquals(listOf(1, 1), List(2) { batch.add() })
    }
}
