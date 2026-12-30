package app.finanzas.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import app.finanzas.R
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.EnrolledSource
import app.finanzas.capture.SupportedBanks
import app.finanzas.data.AccountInput
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.parser.ManualAmount
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.errorText
import app.finanzas.ui.theme.LocalSpacing

/** The first-run gate stays in place until at least one current balance is saved. */
@Composable
fun OnboardingScreen(
    accounts: List<AccountEntity>?,
    sources: List<EnrolledSource>,
    notificationAccess: Boolean,
    errorCode: String?,
    onSave: (AccountInput) -> Unit,
    onContinue: () -> Unit,
    onOpenNotificationSettings: () -> Unit
) {
    if (accounts == null) {
        LoadingContent()
        return
    }
    val spacing = LocalSpacing.current
    var adding by rememberSaveable { mutableStateOf(accounts.isEmpty()) }
    var savingCount by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(accounts.size, errorCode) {
        if (savingCount?.let { accounts.size > it } == true) {
            adding = false
            savingCount = null
        } else if (errorCode != null) {
            savingCount = null
        }
    }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(spacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.l)
        ) {
            Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.titleLarge)
            listOf(R.string.onboarding_local, R.string.onboarding_network, R.string.onboarding_lock).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
            if (adding) {
                Text(stringResource(R.string.onboarding_balance_explain), style = MaterialTheme.typography.bodyMedium)
                FirstRunAccountForm(errorCode, savingCount != null, onSave = { input ->
                    savingCount = accounts.size
                    onSave(input)
                })
                if (accounts.isNotEmpty()) {
                    TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) }
                }
            } else {
                Text(stringResource(R.string.onboarding_accounts_title), style = MaterialTheme.typography.titleMedium)
                accounts.filter { it.owned && !it.archived }.forEach { account ->
                    Text("${account.label}: ${Money.format(account.openingBalanceMinor)}")
                }
                Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.onboarding_add_account))
                }
                val banks = sources.filter { it.route == CaptureRoute.NOTIFICATION }
                    .map(EnrolledSource::label).distinct().joinToString(", ")
                Text(
                    stringResource(
                        R.string.onboarding_sources,
                        banks.ifEmpty {
                            stringResource(R.string.onboarding_no_sources)
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!notificationAccess) {
                    Text(stringResource(R.string.onboarding_notification_permission))
                    TextButton(onClick = onOpenNotificationSettings) {
                        Text(stringResource(R.string.capture_notification_open))
                    }
                }
                Button(
                    onClick = onContinue,
                    enabled = accounts.any { it.owned && !it.archived },
                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
                ) { Text(stringResource(R.string.onboarding_continue)) }
            }
        }
    }
}

@Composable
private fun FirstRunAccountForm(errorCode: String?, saving: Boolean, onSave: (AccountInput) -> Unit) {
    val spacing = LocalSpacing.current
    var label by rememberSaveable { mutableStateOf("") }
    var bank by rememberSaveable { mutableStateOf(SupportedBanks.BANCOLOMBIA) }
    var last4 by rememberSaveable { mutableStateOf("") }
    var debitCards by rememberSaveable { mutableStateOf("") }
    var balance by rememberSaveable { mutableStateOf("") }
    val minor = ManualAmount.toBalanceMinorUnits(balance)
    val balanceError = balance.isNotBlank() && minor == null
    val ready = label.isNotBlank() && minor != null && (bank != SupportedBanks.BANCOLOMBIA || last4.length == 4)
    Text(stringResource(R.string.onboarding_account), style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        value = label,
        onValueChange = { label = it.take(40) },
        label = { Text(stringResource(R.string.account_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Text(stringResource(R.string.sources_bank), style = MaterialTheme.typography.bodySmall)
    listOf(
        SupportedBanks.BANCOLOMBIA to R.string.account_bank_bancolombia,
        SupportedBanks.NEQUI to R.string.account_bank_nequi,
        SupportedBanks.NU to R.string.account_bank_nu,
        "other" to R.string.account_bank_other
    ).chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            row.forEach { (id, title) ->
                FilterChip(selected = bank == id, onClick = { bank = id }, label = { Text(stringResource(title)) })
            }
        }
    }
    if (bank == SupportedBanks.BANCOLOMBIA || bank == "other") {
        OutlinedTextField(
            value = last4,
            onValueChange = { last4 = it.filter(Char::isDigit).take(4) },
            label = { Text(stringResource(R.string.account_last4)) },
            supportingText = {
                if (bank == SupportedBanks.BANCOLOMBIA) Text(stringResource(R.string.onboarding_last4_required))
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (bank == SupportedBanks.BANCOLOMBIA) {
        OutlinedTextField(
            value = debitCards,
            onValueChange = { debitCards = it.filter { ch -> ch.isDigit() || ch == ',' || ch == ' ' }.take(60) },
            label = { Text(stringResource(R.string.account_debit_card_last4)) },
            supportingText = { Text(stringResource(R.string.account_debit_card_hint)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
    OutlinedTextField(
        value = balance,
        onValueChange = { balance = it.take(24) },
        label = { Text(stringResource(R.string.onboarding_current_balance)) },
        isError = balanceError,
        supportingText = {
            Text(stringResource(if (balanceError) R.string.error_opening else R.string.onboarding_zero_allowed))
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (errorCode != null) Text(errorText(errorCode), color = MaterialTheme.colorScheme.error)
    if (!ready) Text(stringResource(R.string.onboarding_save_help), style = MaterialTheme.typography.bodySmall)
    Button(
        enabled = !saving && ready,
        onClick = {
            val now = LedgerTime.nowLocal()
            onSave(
                AccountInput(
                    label = label,
                    type = if (bank in setOf(SupportedBanks.NEQUI, SupportedBanks.NU)) {
                        AccountType.WALLET
                    } else {
                        AccountType.SAVINGS
                    },
                    bankId = bank.takeUnless { it == "other" },
                    last4 = last4.takeIf { bank in setOf(SupportedBanks.BANCOLOMBIA, "other") && it.isNotEmpty() },
                    openingBalanceMinor = minor ?: 0L,
                    openingDate = now.toLocalDate(),
                    openingAt = now,
                    debitCardLast4s = if (bank == SupportedBanks.BANCOLOMBIA) {
                        debitCards.split(',').map(String::trim).filter(String::isNotEmpty)
                    } else {
                        emptyList()
                    }
                )
            )
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
    ) { Text(stringResource(R.string.save)) }
}
