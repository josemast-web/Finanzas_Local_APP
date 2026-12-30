package app.finanzas.ui.ledger

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.CalendarDay
import app.finanzas.domain.CategoryStyle
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.PayeeBrand
import app.finanzas.domain.PlannedPayment
import app.finanzas.domain.dayFace
import app.finanzas.parser.TxType
import app.finanzas.ui.components.TypeIcon
import app.finanzas.ui.components.brandImage
import app.finanzas.ui.components.categoryColor
import app.finanzas.ui.components.categoryIcon
import app.finanzas.ui.components.icon
import app.finanzas.ui.components.label
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalDate

@Composable
internal fun DayCell(
    day: CalendarDay<TransactionRow>,
    categories: Map<String, CategoryEntity>,
    planned: List<PlannedPayment>,
    today: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onSelect: (LocalDate) -> Unit
) {
    val spacing = LocalSpacing.current
    val colors = MaterialTheme.colorScheme
    val face = remember(day) { dayFace(day.rows.map { it.tx }) }
    val pending = day.rows.count { it.tx.status == LedgerStatus.PENDING }
    val scheduled = day.bills.isNotEmpty() || day.maturities.isNotEmpty() || planned.isNotEmpty()
    val description = dayDescription(day, planned, pending, today)
    Box(
        modifier
            .heightIn(min = spacing.xxxl * textGrowth())
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .selectable(selected) { onSelect(day.date) }
            .clearAndSetSemantics { contentDescription = description }
            .padding(spacing.xs / 2),
        contentAlignment = Alignment.Center
    ) {
        if (face == null && !scheduled) {
            DayNumber(day.date.dayOfMonth, today, selected, Modifier)
            return@Box
        }
        Box(
            Modifier.size((spacing.xxl + spacing.xs) * textGrowth()).clip(MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center
        ) {
            if (face != null) FaceTile(face, categories[face.categoryId]) else ScheduleTile(day, planned)
        }
        if (day.rows.size > 1 || pending > 0) {
            Mark(
                (if (pending > 0) "!" else "") + day.rows.size,
                if (pending > 0) LocalSemanticColors.current.pending else colors.inverseSurface,
                if (pending > 0) colors.surface else colors.inverseOnSurface,
                Modifier.align(Alignment.TopStart)
            )
        }
        if (face != null && scheduled) {
            Box(
                Modifier.align(Alignment.TopEnd).size(spacing.m).clip(CircleShape)
                    .background(colors.surface).padding(spacing.xs / 2).clip(CircleShape)
                    .background(LocalSemanticColors.current.transfer)
            )
        }
        DayNumber(day.date.dayOfMonth, today, selected, Modifier.align(Alignment.BottomEnd))
    }
}

/** Brand mark, then category icon, then initials, then the movement type. */
@Composable
private fun FaceTile(tx: TransactionEntity, category: CategoryEntity?) {
    val spacing = LocalSpacing.current
    val colors = MaterialTheme.colorScheme
    val image = if (tx.type == TxType.EXPENSE) remember(tx.merchant) { brandImage(tx.merchant) } else null
    val initials = tx.merchant?.takeIf { tx.type == TxType.EXPENSE }?.let(PayeeBrand::initials).orEmpty()
    when {
        image != null -> TileBox(colorResource(R.color.launcher_foreground)) {
            Image(painterResource(image), null, Modifier.size(spacing.xl))
        }
        category != null -> {
            val tint = categoryColor(CategoryStyle.colorOf(category))
            TileBox(tint.copy(alpha = TILE_TINT)) {
                Icon(categoryIcon(CategoryStyle.iconOf(category)), null, tint = tint)
            }
        }
        initials.isNotEmpty() -> TileBox(colors.primaryContainer) {
            Text(initials, style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
        else -> TileBox(colors.background) { TypeIcon(tx.type) }
    }
}

/** Nothing has happened yet on this day, so the tile is faded. Never shows an amount. */
@Composable
private fun ScheduleTile(day: CalendarDay<TransactionRow>, planned: List<PlannedPayment>) {
    val tint = LocalSemanticColors.current.transfer
    val service = day.bills.firstOrNull()?.service
    val key = planned.firstOrNull { it.seriesKey != null }?.seriesKey
    val image = remember(key) { brandImage(key) }
    Box(Modifier.alpha(PLANNED_ALPHA)) {
        when {
            service != null -> TileBox(MaterialTheme.colorScheme.background) {
                Icon(painterResource(service.icon()), null, tint = tint)
            }
            image != null -> TileBox(colorResource(R.color.launcher_foreground)) {
                Image(painterResource(image), null, Modifier.size(LocalSpacing.current.xl))
            }
            key != null -> TileBox(MaterialTheme.colorScheme.background) {
                Icon(categoryIcon("Receipt"), null, tint = tint)
            }
            else -> TileBox(MaterialTheme.colorScheme.background) {
                Text(
                    stringResource(R.string.nu_position_cdt),
                    style = MaterialTheme.typography.labelSmall,
                    color = tint
                )
            }
        }
    }
}

@Composable
private fun TileBox(color: Color, content: @Composable () -> Unit) {
    Box(
        Modifier.size((LocalSpacing.current.xxl + LocalSpacing.current.xs) * textGrowth()).background(color),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun DayNumber(number: Int, today: Boolean, selected: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val (background, content) = when {
        selected -> colors.primary to colors.onPrimary
        today -> colors.inverseSurface to colors.inverseOnSurface
        else -> colors.surface to colors.onSurface
    }
    Mark(number.toString(), background, content, modifier)
}

@Composable
private fun Mark(text: String, background: Color, content: Color, modifier: Modifier) {
    val spacing = LocalSpacing.current
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Bold,
        color = content,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier.clip(CircleShape).background(background)
            .defaultMinSize(minWidth = spacing.l).padding(horizontal = spacing.xs)
    )
}

@Composable
private fun dayDescription(
    day: CalendarDay<TransactionRow>,
    planned: List<PlannedPayment>,
    pending: Int,
    today: Boolean
): String = listOfNotNull(
    stringResource(R.string.calendar_today).takeIf { today },
    LedgerTime.displayDay(day.date),
    pluralStringResource(R.plurals.calendar_count, day.rows.size, day.rows.size),
    if (pending > 0) pluralStringResource(R.plurals.calendar_unconfirmed, pending, pending) else null,
    stringResource(R.string.nu_position_cdt).takeIf { day.maturities.isNotEmpty() },
    day.bills.filter { bill -> planned.none { it.service == bill.service } }
        .map { stringResource(it.service.label()) }.joinToString(", ").ifEmpty { null },
    planned.map { plannedLabel(it) }.joinToString(", ").ifEmpty { null }
        ?.let { stringResource(R.string.planned_spoken, it) }
).joinToString(", ")

private const val TILE_TINT = 0.14f
private const val PLANNED_ALPHA = 0.55f
