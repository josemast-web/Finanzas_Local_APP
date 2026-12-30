package app.finanzas.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.finanzas.R
import app.finanzas.ui.theme.LocalSpacing

/** Height the floating bar covers on screens that scroll behind it; zero elsewhere. */
val LocalBottomBarSpace = staticCompositionLocalOf { 0.dp }

class BarTab(val title: String, val icon: ImageVector, val badge: Int, val selected: Boolean, val onClick: () -> Unit)

/** Floating navigation: icons for every tab, a label on the current one and an optional add button. */
@Composable
fun FloatingBar(tabs: List<BarTab>, onAdd: (() -> Unit)?) {
    val spacing = LocalSpacing.current
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = spacing.l, vertical = spacing.s),
        horizontalArrangement = Arrangement.spacedBy(spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = CircleShape,
            color = colors.surface,
            shadowElevation = spacing.xs
        ) {
            Row(
                Modifier.padding(spacing.xs).selectableGroup(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { TabItem(it) }
            }
        }
        if (onAdd != null) {
            Surface(
                onClick = onAdd,
                modifier = Modifier.size(spacing.xxxl + spacing.s),
                shape = CircleShape,
                color = colors.primary,
                contentColor = colors.onPrimary,
                shadowElevation = spacing.xs
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.cd_add_movement),
                    modifier = Modifier.padding(spacing.l)
                )
            }
        }
    }
}

@Composable
private fun RowScope.TabItem(tab: BarTab) {
    val spacing = LocalSpacing.current
    val colors = MaterialTheme.colorScheme
    val tint = if (tab.selected) colors.primary else colors.onSurfaceVariant
    // The top bar already names the screen, so very large text drops the label instead of clipping it.
    val labeled = tab.selected && LocalDensity.current.fontScale <= LABEL_SCALE
    Row(
        (if (tab.selected) Modifier.weight(1f) else Modifier.size(spacing.xxxl))
            .heightIn(min = spacing.xxxl)
            .clip(CircleShape)
            .background(if (tab.selected) colors.secondaryContainer else Color.Transparent)
            .selectable(tab.selected, role = Role.Tab, onClick = tab.onClick)
            .semantics { if (!labeled) contentDescription = tab.title },
        horizontalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BadgedBox(badge = { if (tab.badge > 0) Badge { Text(tab.badge.toString()) } }) {
            Icon(tab.icon, contentDescription = null, tint = tint)
        }
        if (labeled) {
            Text(
                tab.title,
                // Clears the badge that overhangs the icon.
                modifier = Modifier.padding(start = if (tab.badge > 0) spacing.s else 0.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Single choice between views of one screen. The chosen option is raised and bold, not only tinted. */
@Composable
fun PillSwitch(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val spacing = LocalSpacing.current
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = CircleShape, color = colors.secondaryContainer) {
        Row(Modifier.padding(spacing.xs).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { index, label ->
                val active = index == selected
                Row(
                    Modifier.weight(1f)
                        .heightIn(min = spacing.xxxl)
                        .clip(CircleShape)
                        .background(if (active) colors.surface else Color.Transparent)
                        .selectable(active, role = Role.RadioButton) { onChange(index) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) colors.onSurface else colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private const val LABEL_SCALE = 1.3f
