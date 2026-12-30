package app.finanzas.domain

import java.time.YearMonth

/** Wall-calendar order: an earlier month lies on top of a later one and is the sheet that moves. */
object SheetTurn {
    fun turns(sheet: YearMonth, from: YearMonth, to: YearMonth): Boolean = from != to && sheet == minOf(from, to)

    /** Higher is closer to the viewer. */
    fun depth(sheet: YearMonth): Float = -(sheet.year * MONTHS + sheet.monthValue).toFloat()

    private const val MONTHS = 12
}
