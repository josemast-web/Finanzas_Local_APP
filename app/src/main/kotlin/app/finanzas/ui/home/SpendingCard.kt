package app.finanzas.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.finanzas.R
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.SpendingSnapshot
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun SpendingCard(snapshot: SpendingSnapshot, onSettings: () -> Unit) {
    val spacing = LocalSpacing.current
    val level = snapshot.level
    val amounts = snapshot.limits.levels
    val color = when (level) {
        0 -> MaterialTheme.colorScheme.primary
        amounts.size -> MaterialTheme.colorScheme.error
        else -> LocalSemanticColors.current.pending
    }
    val spent = snapshot.total.coerceAtLeast(0)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(
                stringResource(R.string.limit_period, LedgerTime.displayDate(snapshot.start)),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                Money.format(spent),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                stringResource(
                    R.string.limit_progress,
                    snapshot.progressBasisPoints / 100,
                    Money.format(snapshot.target)
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            LinearProgressIndicator(
                progress = { snapshot.progressBasisPoints / 10_000f },
                modifier = Modifier.fillMaxWidth().height(spacing.s),
                color = color
            )
            if (level > 0) {
                Text(
                    stringResource(R.string.limit_crossed, level, Money.format(amounts[level - 1])),
                    color = color,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            TextButton(onClick = onSettings) { Text(stringResource(R.string.limit_edit)) }
        }
    }
}
