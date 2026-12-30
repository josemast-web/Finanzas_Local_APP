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
    fun build(month: YearMonth, movements: List<ChartMovement>, maxSlices: Int = MAX_SLICES): ExpenseChartData? = try {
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
        val shown = if (ordered.size <= maxSlices) ordered.size else maxSlices - 1
        val top = ordered.take(shown)
        val rest = ordered.drop(shown)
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

    /** Keeps each slice's own color when free and gives repeats an unused one, so neighbors differ. */
    fun distinctColors(preferred: List<Int?>, paletteSize: Int): List<Int> {
        val used = mutableSetOf<Int>()
        return preferred.mapIndexed { index, wanted ->
            val color = wanted?.takeIf { it !in used }
                ?: (0 until paletteSize).firstOrNull { it !in used && it !in preferred }
                ?: (0 until paletteSize).firstOrNull { it !in used }
                ?: (index % paletteSize)
            used += color
            color
        }
    }

    private const val MAX_SLICES = 5
    private const val BASIS_POINTS = 10_000
}
