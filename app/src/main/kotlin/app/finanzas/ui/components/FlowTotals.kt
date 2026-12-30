package app.finanzas.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import app.finanzas.ui.theme.LocalSpacing

/** Month totals side by side, shared by Resumen and Calendario. Long or large text stacks. */
@Composable
fun FlowTotals(items: List<FlowValue>) {
    val spacing = LocalSpacing.current
    val stacked = LocalDensity.current.fontScale > STACK_SCALE || items.any { it.value.length > STACK_LENGTH }
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            items.forEach { FlowTile(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            items.forEach { FlowTile(it, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun FlowTile(item: FlowValue, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(LocalSpacing.current.m)) {
            Text(
                stringResource(item.label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RollingAmount(item.value, MaterialTheme.typography.titleMedium, color = item.color)
        }
    }
}

private const val STACK_SCALE = 1.25f
internal const val STACK_LENGTH = 15
