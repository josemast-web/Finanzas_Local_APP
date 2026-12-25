package app.finanzas.ui.home

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.domain.Money
import app.finanzas.domain.MonthSummary
import app.finanzas.ui.AppUiState
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.MonthHeader
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.ledger.AccountView
import app.finanzas.ui.ledger.MonthState
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

/** Resumen (F08): confirmed totals first; Pending on a separate line, never inside a total. */
@Composable
fun HomeScreen(
    app: AppUiState,
    month: MonthState?,
    accounts: List<AccountView>?,
    categories: List<CategoryEntity>,
    onShiftMonth: (Long) -> Unit,
    onAddMovement: () -> Unit,
    onSetupCapture: () -> Unit,
    onBackup: () -> Unit,
    onRegisterPayroll: () -> Unit,
    onPayrollDone: () -> Unit,
    onCategory: (String?) -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    var figuresVisible by rememberSaveable { mutableStateOf(true) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        PayrollNotice(app.settings.payrollDoneMonth, onRegisterPayroll, onPayrollDone)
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
        MonthHeader(month.month, onShiftMonth)
        when (val s = month.summary) {
            MonthSummary.Overflow -> WarningBanner(stringResource(R.string.summary_overflow))
            is MonthSummary.Ok -> {
                BalanceHero(accounts, s, figuresVisible) { figuresVisible = !figuresVisible }
                if (s.pendingCount > 0) PendingCard(s, figuresVisible, onReview)
                if (month.rows.isEmpty()) {
                    EmptyMonth(onAddMovement, onSetupCapture)
                } else {
                    SummaryContent(s, month, categories, figuresVisible, onCategory)
                }
            }
        }
    }
}

@Composable
private fun SummaryContent(
    s: MonthSummary.Ok,
    month: MonthState,
    categories: List<CategoryEntity>,
    figuresVisible: Boolean,
    onCategory: (String?) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(LocalSpacing.current.l),
            verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
        ) {
            val net = if (!figuresVisible) {
                stringResource(R.string.hero_hidden)
            } else {
                if (s.netMinor == Long.MIN_VALUE) {
                    stringResource(R.string.hero_balance_unavailable)
                } else {
                    (if (s.netMinor < 0) "-" else "+") + Money.format(kotlin.math.abs(s.netMinor))
                }
            }
            TotalLine(stringResource(R.string.summary_net), net, MaterialTheme.colorScheme.onSurface, big = true)
        }
    }
    if (figuresVisible) ExpenseChartsSection(month.month, month.reportRows, categories)
    if (figuresVisible && s.byCategory.isNotEmpty()) {
        SectionHeader(stringResource(R.string.summary_by_category))
        val names = categories.associateBy({ it.id }, { it.name })
        s.byCategory.forEach { total ->
            ListItem(
                headlineContent = { Text(total.categoryId?.let(names::get) ?: stringResource(R.string.no_category)) },
                trailingContent = {
                    Text(
                        "-" + Money.format(total.expenseMinor.coerceAtLeast(0)),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                    )
                },
                modifier = Modifier
                    .heightIn(min = LocalSpacing.current.minRowHeight)
                    .clickable { onCategory(total.categoryId) }
            )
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
            containerColor = semantic.pending.copy(alpha = PENDING_TINT)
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
                    if (figuresVisible) Money.format(s.pendingAmountMinor) else stringResource(R.string.hero_hidden)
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
private fun TotalLine(label: String, value: String, color: androidx.compose.ui.graphics.Color, big: Boolean = false) {
    val style: TextStyle = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "$label, $value" }) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = style.copy(fontFeatureSettings = "tnum"), color = color)
    }
}

@Composable
private fun EmptyMonth(onAddMovement: () -> Unit, onSetupCapture: () -> Unit) {
    val spacing = LocalSpacing.current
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

private const val PENDING_TINT = 0.12f
