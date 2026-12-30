package app.finanzas.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.finanzas.R
import app.finanzas.domain.AccountBalance
import app.finanzas.domain.Money
import app.finanzas.domain.MonthSummary
import app.finanzas.ui.ledger.AccountView
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

/** Today's estimate across accounts. The selected month never changes this card. */
@Composable
fun BalanceHero(accounts: List<AccountView>, visible: Boolean, onToggle: () -> Unit) {
    val spacing = LocalSpacing.current
    val semantic = LocalSemanticColors.current
    val surface = MaterialTheme.colorScheme.surface
    val balance = AccountBalance.total(
        accounts.filter { it.account.owned && !it.account.archived }.map { it.balanceMinor }
    )
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.background(Brush.linearGradient(listOf(semantic.heroStart, surface)))
                .padding(spacing.l),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.hero_balance),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(onClick = onToggle) {
                    Icon(
                        painterResource(if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                        contentDescription = stringResource(if (visible) R.string.hero_hide else R.string.hero_show),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = if (!visible) {
                    stringResource(R.string.hero_hidden)
                } else {
                    balance?.takeUnless { it == Long.MIN_VALUE }?.let(::formatBalance)
                        ?: stringResource(R.string.hero_balance_unavailable)
                },
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** Income and net expense of the selected month. Values reflow to one column when they do not fit. */
@Composable
fun MonthFlow(summary: MonthSummary.Ok, visible: Boolean) {
    val spacing = LocalSpacing.current
    val semantic = LocalSemanticColors.current
    val hidden = stringResource(R.string.hero_hidden)
    val income = if (visible) "+" + Money.format(summary.incomeMinor) else hidden
    val expense = if (visible) {
        Money.netExpense(summary.expenseMinor) ?: stringResource(R.string.hero_balance_unavailable)
    } else {
        hidden
    }
    val stacked = LocalDensity.current.fontScale > STACK_SCALE || maxOf(income.length, expense.length) > STACK_LENGTH

    @Composable
    fun Pills(modifier: Modifier) {
        FlowPill(stringResource(R.string.hero_income), income, "↑", semantic.income, modifier)
        FlowPill(stringResource(R.string.hero_expense), expense, "↓", semantic.expense, modifier)
    }
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) { Pills(Modifier.fillMaxWidth()) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) { Pills(Modifier.weight(1f)) }
    }
}

@Composable
private fun FlowPill(
    label: String,
    value: String,
    symbol: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier
) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.small, color = color.copy(alpha = 0.10f)) {
        Column(Modifier.padding(LocalSpacing.current.s)) {
            Text("$symbol $label", style = MaterialTheme.typography.labelMedium, color = color)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatBalance(minor: Long): String =
    if (minor < 0) "-" + Money.format(Math.negateExact(minor)) else Money.format(minor)

private const val STACK_SCALE = 1.25f
private const val STACK_LENGTH = 15
