package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.parser.TxType
import java.math.BigInteger
import java.time.LocalDateTime
import java.time.YearMonth

data class ChartMovement(
    val occurredAt: String,
    val type: TxType,
    val status: LedgerStatus,
    val categoryId: String?,
    val amountMinor: Long,
    val excludeFromReports: Boolean = false
)

data class ExpenseSlice(val categoryId: String?, val amountMinor: Long, val other: Boolean = false)

data class ExpenseChartData(val dailyMinor: List<Long>, val slices: List<ExpenseSlice>, val totalMinor: Long)

/** Gross confirmed expenses only; refunds and Pending stay outside both charts. */
object ExpenseCharts {
    fun build(month: YearMonth, movements: List<ChartMovement>): ExpenseChartData? = try {
        val daily = LongArray(month.lengthOfMonth())
        val byCategory = linkedMapOf<String?, Long>()
        var total = 0L
        for (movement in movements) {
            if (movement.excludeFromReports ||
                movement.status != LedgerStatus.CONFIRMED ||
                movement.type != TxType.EXPENSE
            ) {
                continue
            }
            val time = LocalDateTime.parse(movement.occurredAt)
            if (YearMonth.from(time) != month || movement.amountMinor <= 0L) return null
            val day = time.dayOfMonth - 1
            daily[day] = Math.addExact(daily[day], movement.amountMinor)
            byCategory[movement.categoryId] =
                Math.addExact(byCategory[movement.categoryId] ?: 0L, movement.amountMinor)
            total = Math.addExact(total, movement.amountMinor)
        }
        val ordered = byCategory.map { ExpenseSlice(it.key, it.value) }.sortedByDescending { it.amountMinor }
        val top = ordered.take(MAX_SLICES - 1)
        val rest = ordered.drop(MAX_SLICES - 1)
        val slices = if (rest.isEmpty()) {
            top
        } else {
            top + ExpenseSlice(
                categoryId = null,
                amountMinor = rest.fold(0L) { acc, slice -> Math.addExact(acc, slice.amountMinor) },
                other = true
            )
        }
        ExpenseChartData(daily.toList(), slices, total)
    } catch (_: ArithmeticException) {
        null
    } catch (_: java.time.format.DateTimeParseException) {
        null
    }

    /** Geometry uses integer basis points; no floating point amount arithmetic. */
    fun basisPoints(part: Long, whole: Long): Int = if (whole <= 0L || part <= 0L) {
        0
    } else {
        BigInteger.valueOf(part)
            .multiply(BigInteger.valueOf(BASIS_POINTS.toLong()))
            .divide(BigInteger.valueOf(whole))
            .toInt().coerceIn(0, BASIS_POINTS)
    }

    private const val MAX_SLICES = 5
    private const val BASIS_POINTS = 10_000
}
