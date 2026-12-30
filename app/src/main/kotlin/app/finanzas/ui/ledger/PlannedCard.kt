package app.finanzas.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.finanzas.R
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.PlannedPayment
import app.finanzas.domain.PlannedPayments
import app.finanzas.ui.components.RollingAmount
import app.finanzas.ui.components.label
import app.finanzas.ui.planning.recurringLabel
import app.finanzas.ui.theme.LocalSpacing

/** Expected payments of the month, kept apart from confirmed money. Opens to show what it adds. */
@Composable
fun PlannedCard(payments: List<PlannedPayment>) {
    val spacing = LocalSpacing.current
    val total = PlannedPayments.total(payments)
    var open by rememberSaveable { mutableStateOf(false) }
    val amount = when {
        payments.isEmpty() -> stringResource(R.string.planned_none)
        total.withoutAmount == payments.size -> stringResource(R.string.planned_no_amounts)
        else -> total.knownMinor?.let(Money::format) ?: stringResource(R.string.hero_balance_unavailable)
    }
    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    Surface(
        onClick = { open = !open },
        enabled = payments.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface
    ) {
        Column(Modifier.padding(spacing.m), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.planned_title), style = MaterialTheme.typography.labelMedium)
            // Only figures roll; words such as "Nada previsto" are plain text.
            if (amount.any(Char::isDigit)) RollingAmount(amount, style) else Text(amount, style = style)
            if (payments.isNotEmpty()) {
                Text(plannedCaption(payments.size, total.withoutAmount), style = MaterialTheme.typography.bodySmall)
                if (open) payments.forEach { PlannedLine(it) }
                Text(
                    stringResource(if (open) R.string.planned_hide else R.string.planned_show),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun plannedCaption(count: Int, withoutAmount: Int): String = listOfNotNull(
    pluralStringResource(R.plurals.planned_count, count, count),
    if (withoutAmount > 0) {
        pluralStringResource(R.plurals.planned_missing, withoutAmount, withoutAmount)
    } else {
        null
    }
).joinToString(" · ")

@Composable
fun plannedLabel(payment: PlannedPayment): String =
    payment.service?.let { stringResource(it.label()) } ?: recurringLabel(payment.seriesKey.orEmpty())

/** One expected payment; the caller sets the content color. */
@Composable
fun PlannedLine(payment: PlannedPayment, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Row(
        modifier.fillMaxWidth().heightIn(min = spacing.xxl),
        horizontalArrangement = Arrangement.spacedBy(spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(plannedLabel(payment), style = MaterialTheme.typography.bodyMedium)
            Text(LedgerTime.displayDate(payment.date), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            payment.amountMinor?.let { stringResource(R.string.planned_estimate, Money.format(it)) }
                ?: stringResource(R.string.planned_no_amount),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
        )
    }
}
