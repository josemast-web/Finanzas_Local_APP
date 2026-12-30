package app.finanzas.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import app.finanzas.ui.theme.LocalSpacing

/** Card with an optional heading, for fields or text that belong together (docs/11 section 9). */
@Composable
fun SectionCard(title: String? = null, gap: Dp = LocalSpacing.current.m, content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalSpacing.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(gap)) {
            if (title != null) SectionHeader(title)
            content()
        }
    }
}

/** Short list drawn as one card. Long lists use [GroupedRow] so they stay lazy. */
@Composable
fun <T> RowGroup(items: List<T>, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) {
    if (items.isEmpty()) return
    Card(modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            if (index > 0) RowDivider()
            row(item)
        }
    }
}

/** One lazy item of a card: only the first and last rows round their outer corners. */
@Composable
fun GroupedRow(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val card = MaterialTheme.shapes.medium
    val flat = CornerSize(0)
    val first = index == 0
    val last = index == count - 1
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = card.copy(
            topStart = if (first) card.topStart else flat,
            topEnd = if (first) card.topEnd else flat,
            bottomEnd = if (last) card.bottomEnd else flat,
            bottomStart = if (last) card.bottomStart else flat
        ),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column {
            if (!first) RowDivider()
            content()
        }
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(Modifier.padding(horizontal = LocalSpacing.current.l))

/** Decorative icon on a soft tile of its own color; the row text names it. */
@Composable
fun IconTile(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = MaterialTheme.shapes.small
) {
    val spacing = LocalSpacing.current
    Box(
        Modifier.size(spacing.xxl + spacing.s).clip(shape).background(tint.copy(alpha = TILE_ALPHA)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = null, tint = tint) }
}

internal const val TILE_ALPHA = 0.14f
