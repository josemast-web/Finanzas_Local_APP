package app.finanzas.ui.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.DefaultCameraDistance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.SheetTurn
import app.finanzas.ui.theme.LocalSpacing
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Months as sheets hung from fixed rings. Going forward lifts the current sheet away; going back
 * lowers the earlier one over it. Compose follows the system animation scale, so "remove
 * animations" swaps the sheets at once.
 */
@Composable
fun CalendarSheet(
    page: SheetPage,
    categories: Map<String, CategoryEntity>,
    today: LocalDate,
    selected: LocalDate?,
    onShift: (Long) -> Unit,
    onToday: () -> Unit,
    onSelect: (LocalDate) -> Unit
) {
    val transition = updateTransition(page, label = "sheet")
    Box {
        transition.AnimatedContent(
            contentKey = { it.month },
            contentAlignment = Alignment.TopCenter,
            transitionSpec = {
                ContentTransform(
                    // The turn itself is drawn below; these only keep both sheets alive meanwhile.
                    targetContentEnter = EnterTransition.None,
                    initialContentExit = ExitTransition.KeepUntilTransitionsFinished,
                    targetContentZIndex = SheetTurn.depth(targetState.month),
                    sizeTransform = SizeTransform(clip = false) { _, _ -> tween(TURN_MS) }
                )
            }
        ) { shown ->
            val turns = SheetTurn.turns(
                shown.month,
                transition.currentState.month,
                transition.targetState.month
            )
            val angle = this.transition.animateFloat(
                transitionSpec = { tween(TURN_MS, easing = FastOutSlowInEasing) },
                label = "turn"
            ) { state -> if (state == EnterExitState.Visible || !turns) 0f else LIFTED }
            MonthSheet(shown, categories, today, selected, { angle.value }, onShift, onToday, onSelect)
        }
        BindingRings()
    }
}

@Composable
private fun MonthSheet(
    page: SheetPage,
    categories: Map<String, CategoryEntity>,
    today: LocalDate,
    selected: LocalDate?,
    angle: () -> Float,
    onShift: (Long) -> Unit,
    onToday: () -> Unit,
    onSelect: (LocalDate) -> Unit
) {
    val spacing = LocalSpacing.current
    Card(Modifier.fillMaxWidth().padding(top = spacing.s).hinged(angle)) {
        SheetHeader(page.month, atToday = selected == today, onShift = onShift, onToday = onToday)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // 44dp wide cells let seven days fit a 360dp phone without scrolling; height stays 48dp.
            val cell = (spacing.xxxl - spacing.xs) * textGrowth()
            Column(Modifier.horizontalScroll(rememberScrollState()).width(maxOf(maxWidth, cell * DAYS))) {
                WeekdayRow()
                page.weeks.forEach { week ->
                    Row {
                        week.forEach { day ->
                            if (day == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                DayCell(
                                    day,
                                    categories,
                                    page.planned[day.date].orEmpty(),
                                    day.date == today,
                                    day.date == selected,
                                    Modifier.weight(1f),
                                    onSelect
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.calendar_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = spacing.l, vertical = spacing.m)
        )
    }
}

/** Turns around the top edge and darkens with the angle. Reads the angle only while drawing. */
private fun Modifier.hinged(angle: () -> Float): Modifier = graphicsLayer {
    rotationX = angle()
    transformOrigin = TransformOrigin(CENTER, 0f)
    // Offscreen only while moving, so the shade stays inside the rounded card.
    if (angle() > 0f) compositingStrategy = CompositingStrategy.Offscreen
    // The camera must stay farther than the sheet is tall, or its lower edge crosses the lens.
    cameraDistance = maxOf(DefaultCameraDistance, size.height * CAMERA_SHEETS / CAMERA_UNIT)
}.drawWithContent {
    // Edge-on there is nothing to see, and the projection is degenerate.
    if (angle() < LIFTED) drawContent()
    val shade = angle() / LIFTED * MAX_SHADE
    if (shade > 0f && shade < MAX_SHADE) drawRect(Color.Black.copy(alpha = shade), blendMode = BlendMode.SrcAtop)
}

/** Decorative: no semantics. */
@Composable
private fun BindingRings() {
    val spacing = LocalSpacing.current
    val color = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(spacing.l).padding(horizontal = spacing.xl)) {
        val stroke = spacing.xs.toPx()
        repeat(RINGS) { index ->
            val x = size.width * index / (RINGS - 1)
            drawLine(color, Offset(x, stroke / 2), Offset(x, size.height - stroke / 2), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun SheetHeader(month: YearMonth, atToday: Boolean, onShift: (Long) -> Unit, onToday: () -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        Modifier.fillMaxWidth().padding(start = spacing.l, end = spacing.xs, top = spacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            LedgerTime.displayMonth(month),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        if (!atToday) FilledTonalButton(onClick = onToday) { Text(stringResource(R.string.calendar_today)) }
        IconButton(onClick = { onShift(-1) }) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(R.string.cd_prev_month))
        }
        IconButton(onClick = { onShift(1) }) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.cd_next_month))
        }
    }
}

@Composable
private fun WeekdayRow() {
    val locale = remember { Locale.forLanguageTag("es-CO") }
    Row {
        DayOfWeek.entries.forEach { weekday ->
            Text(
                weekday.getDisplayName(TextStyle.SHORT, locale).trimEnd('.'),
                modifier = Modifier.weight(1f).padding(vertical = LocalSpacing.current.xs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun textGrowth(): Float = maxOf(1f, LocalDensity.current.fontScale / GROWTH_START)

private const val DAYS = 7
private const val TURN_MS = 450
private const val LIFTED = 90f
private const val CENTER = 0.5f
private const val MAX_SHADE = 0.3f
private const val CAMERA_SHEETS = 3.5f

// The platform measures camera distance in inches of 72 pixels.
private const val CAMERA_UNIT = 72f
private const val RINGS = 13
private const val GROWTH_START = 1.5f
