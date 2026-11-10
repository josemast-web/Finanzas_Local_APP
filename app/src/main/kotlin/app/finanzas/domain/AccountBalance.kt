package app.finanzas.domain

import app.finanzas.parser.TxType
import java.time.LocalDateTime

data class TimedMovement(val occurredAt: String, val type: TxType, val amountMinor: Long)

/** The opening balance is a snapshot: earlier movements remain in history only. */
object AccountBalance {
    fun total(balances: List<Long?>): Long? = try {
        balances.fold(0L) { acc, balance -> Math.addExact(acc, balance ?: return null) }
    } catch (_: ArithmeticException) {
        null
    }

    fun estimate(openingMinor: Long, openingAt: String, movements: List<TimedMovement>): Long? {
        val anchor = runCatching { LocalDateTime.parse(openingAt) }.getOrNull() ?: return null
        val after = mutableListOf<Pair<TxType, Long>>()
        for (movement in movements) {
            val time = runCatching { LocalDateTime.parse(movement.occurredAt) }.getOrNull() ?: return null
            if (time.isAfter(anchor)) after += movement.type to movement.amountMinor
        }
        return SummaryCalculator.balance(openingMinor, after)
    }
}
