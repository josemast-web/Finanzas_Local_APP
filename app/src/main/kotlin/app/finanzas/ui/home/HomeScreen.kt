package app.finanzas.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.domain.BillDate
import app.finanzas.domain.Money
import app.finanzas.domain.MonthSummary
import app.finanzas.domain.NuSavings
import app.finanzas.ui.AppUiState
import app.finanzas.ui.components.BillPayments
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.LocalBottomBarSpace
import app.finanzas.ui.components.MonthHeader
import app.finanzas.ui.components.RollingAmount
import app.finanzas.ui.components.STACK_LENGTH
import app.finanzas.ui.components.SectionCard
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.components.pendingContainer
import app.finanzas.ui.ledger.AccountView
import app.finanzas.ui.ledger.MonthState
import app.finanzas.ui.settings.NuCard
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

/** Resumen (F08): today first, then the chosen month. Pending is never inside a total. */
@Composable
fun HomeScreen(
    app: AppUiState,
    spending: app.finanzas.domain.SpendingSnapshot?,
    onPreferences: () -> Unit,
    month: MonthState?,
    accounts: List<AccountView>?,
    categories: List<CategoryEntity>,
    onShiftMonth: (Long) -> Unit,
    onAddMovement: () -> Unit,
    onSetupCapture: () -> Unit,
    onBackup: () -> Unit,
    onRegisterPayroll: () -> Unit,
    onPayrollDone: () -> Unit,
    onBillDone: (BillDate) -> Unit,
    onNu: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier,
    planning: @Composable () -> Unit = {}
) {
    val spacing = LocalSpacing.current
    val hidden = app.settings.options.hideFigures
    var figuresVisible by rememberSaveable(hidden) { mutableStateOf(!hidden) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(spacing.screenPadding)
            // Keeps the last card clear of the floating bar.
            .padding(bottom = LocalBottomBarSpace.current + spacing.l),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        PayrollNotice(app.settings.payrollDoneMonth, figuresVisible, onRegisterPayroll, onPayrollDone)
        if (app.settings.smsEverGranted && !app.platform.smsReceiveGranted) {
            WarningBanner(stringResource(R.string.banner_sms_revoked))
        }
        if (app.settings.notificationEverEnabled && !app.platform.notificationAccess) {
            WarningBanner(stringResource(R.string.banner_notification_revoked))
        }
        HomeAlerts(app, onSetupCapture, onBackup)
        if (month == null || accounts == null) {
            LoadingContent(Modifier.heightIn(min = spacing.xxxl * 4))
            return@Column
        }
        // Today: nothing in this block depends on the month chosen below.
        SectionHeader(stringResource(R.string.home_today))
        BalanceHero(accounts, figuresVisible) { figuresVisible = !figuresVisible }
        if (figuresVisible) {
            if (spending != null && spending.limits.enabled) SpendingCard(spending, onPreferences)
            BillPayments(app.settings.bills, onBillDone)
            planning()
            accounts.filter { NuSavings.isNu(it.account) && !it.account.archived }.forEach { NuCard(it, onNu) }
        }
        SectionHeader(stringResource(R.string.home_month))
        MonthHeader(month.month, onShiftMonth)
        when (val s = month.summary) {
            MonthSummary.Overflow -> WarningBanner(stringResource(R.string.summary_overflow))
            is MonthSummary.Ok -> {
                if (s.pendingCount > 0) PendingCard(s, figuresVisible, onReview)
                if (month.rows.isEmpty()) {
                    EmptyMonth(onAddMovement, onSetupCapture)
                } else {
                    MonthFlow(s, figuresVisible)
                    NetCard(s, figuresVisible)
                    if (figuresVisible) {
                        ExpenseChartsSection(month.month, month.reportRows, categories, s.expenseMinor, onCategory)
                    }
                }
            }
        }
    }
}

@Composable
private fun NetCard(s: MonthSummary.Ok, figuresVisible: Boolean) {
    val net = when {
        !figuresVisible -> stringResource(R.string.hero_hidden)
        s.netMinor == Long.MIN_VALUE -> stringResource(R.string.hero_balance_unavailable)
        else -> (if (s.netMinor < 0) "-" else "+") + Money.format(kotlin.math.abs(s.netMinor))
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LocalSpacing.current.l)) {
            TotalLine(stringResource(R.string.summary_net), net, MaterialTheme.colorScheme.onSurface, big = true)
        }
    }
}

/** Pending items sit outside totals; one tap takes the owner to review them. */
@Composable
private fun PendingCard(s: MonthSummary.Ok, figuresVisible: Boolean, onReview: () -> Unit) {
    val semantic = LocalSemanticColors.current
    Card(
        onClick = onReview,
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = pendingContainer()
        )
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(LocalSpacing.current.l),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(
                pluralStringResource(
                    R.plurals.summary_pending,
                    s.pendingCount,
                    s.pendingCount,
                    if (figuresVisible) pendingAmounts(s) else stringResource(R.string.hero_hidden)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(R.string.home_review_action),
                style = MaterialTheme.typography.labelLarge,
                color = semantic.pending
            )
        }
    }
}

@Composable
private fun pendingAmounts(s: MonthSummary.Ok): String = listOfNotNull(
    s.pendingInMinor.takeIf { it > 0 }?.let { stringResource(R.string.pending_in, Money.format(it)) },
    s.pendingOutMinor.takeIf { it > 0 }?.let { stringResource(R.string.pending_out, Money.format(it)) }
).joinToString(" · ")

@Composable
private fun TotalLine(label: String, value: String, color: androidx.compose.ui.graphics.Color, big: Boolean = false) {
    val style: TextStyle = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium
    Column(Modifier.clearAndSetSemantics { contentDescription = "$label, $value" }) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // A long amount must be able to wrap, so only the usual lengths roll.
        if (value.length <= STACK_LENGTH) {
            RollingAmount(value, style, color = color)
        } else {
            Text(value, style = style.copy(fontFeatureSettings = "tnum"), color = color)
        }
    }
}

@Composable
private fun EmptyMonth(onAddMovement: () -> Unit, onSetupCapture: () -> Unit) {
    val spacing = LocalSpacing.current
    SectionCard {
        Text(
            stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            stringResource(R.string.empty_month),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onAddMovement, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)) {
            Text(stringResource(R.string.home_add_movement))
        }
        OutlinedButton(onClick = onSetupCapture, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)) {
            Text(stringResource(R.string.home_setup_capture))
        }
    }
}
