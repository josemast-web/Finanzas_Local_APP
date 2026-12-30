package app.finanzas.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.input.KeyboardType
import app.finanzas.R
import app.finanzas.capture.SupportedBanks
import app.finanzas.data.AccountInput
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.NuSavings
import app.finanzas.parser.ManualAmount
import app.finanzas.ui.TrackUnsavedChanges
import app.finanzas.ui.components.IconTile
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.RowGroup
import app.finanzas.ui.components.SectionCard
import app.finanzas.ui.components.errorText
import app.finanzas.ui.ledger.AccountView
import app.finanzas.ui.ledger.DateDialog
import app.finanzas.ui.ledger.PickerButton
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalDate

/** F04: owned accounts with calculated (estimated) balances. */
@Composable
fun AccountsScreen(
    accounts: List<AccountView>?,
    onOpen: (String?) -> Unit,
    onNu: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    if (accounts == null) {
        LoadingContent(modifier)
        return
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.screenPadding)) {
        if (accounts.isEmpty()) {
            Text(
                stringResource(R.string.accounts_empty),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        RowGroup(accounts) { view ->
            Column {
                val a = view.account
                val balance = view.balanceMinor?.takeUnless { it == Long.MIN_VALUE }?.let {
                    stringResource(
                        R.string.account_balance,
                        (if (it < 0) "-" else "") + Money.format(kotlin.math.abs(it))
                    )
                } ?: stringResource(R.string.account_balance_error)
                ListItem(
                    leadingContent = { IconTile(ImageVector.vectorResource(R.drawable.ic_cat_money)) },
                    headlineContent = { Text(a.label) },
                    supportingContent = {
                        Text(
                            listOfNotNull(
                                stringResource(Labels.accountType(a.type)),
                                a.last4?.let { "*$it" },
                                view.debitCardLast4s.takeIf { it.isNotEmpty() }
                                    ?.joinToString(", ") {
                                        "*$it"
                                    }?.let { stringResource(R.string.account_debit_cards, it) },
                                stringResource(R.string.account_archived).takeIf { a.archived }
                            ).joinToString(" - ") + "\n" + balance
                        )
                    },
                    modifier = Modifier.heightIn(min = spacing.minRowHeight).clickable { onOpen(a.id) }
                )
                if (NuSavings.isNu(a) && !a.archived) {
                    TextButton(onClick = { onNu(a.id) }) { Text(stringResource(R.string.nu_manage)) }
                }
            }
        }
        Button(onClick = {
            onOpen(null)
        }, modifier = Modifier.fillMaxWidth().padding(top = spacing.l).heightIn(min = spacing.xxxl)) {
            Text(stringResource(R.string.accounts_add))
        }
    }
}

@Composable
fun AccountFormScreen(
    existing: AccountEntity?,
    existingCards: List<String>,
    errorCode: String?,
    saving: Boolean,
    onSave: (AccountInput) -> Unit,
    onArchive: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: AccountType.SAVINGS) }
    var bank by rememberSaveable { mutableStateOf(existing?.bankId) }
    var last4 by rememberSaveable { mutableStateOf(existing?.last4.orEmpty()) }
    var debitCards by rememberSaveable { mutableStateOf(existingCards.joinToString(", ")) }
    var opening by rememberSaveable {
        mutableStateOf(
            existing?.openingBalanceMinor?.let(Money::editable) ?: ""
        )
    }
    var date by rememberSaveable {
        mutableStateOf(
            existing?.openingDate ?: LedgerTime.nowLocal().toLocalDate().toString()
        )
    }
    var picking by remember { mutableStateOf(false) }
    val openingMinor = if (opening.isBlank()) 0L else ManualAmount.toBalanceMinorUnits(opening)
    val snapshot = listOf(label, type.name, bank, last4, debitCards, opening, date)
    val initial = rememberSaveable { snapshot }
    TrackUnsavedChanges(snapshot != initial)
    var askArchive by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        SectionCard {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(MAX_LABEL_INPUT) },
                label = { Text(stringResource(R.string.account_label)) },
                isError = errorCode == "LABEL",
                supportingText = { if (errorCode == "LABEL") Text(stringResource(R.string.error_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(stringResource(R.string.field_type), style = MaterialTheme.typography.titleSmall)
            AccountType.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                    row.forEach { t ->
                        FilterChip(selected = type == t, onClick = {
                            type = t
                        }, label = { Text(stringResource(Labels.accountType(t))) })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                FilterChip(
                    selected = bank == SupportedBanks.BANCOLOMBIA,
                    onClick = { bank = SupportedBanks.BANCOLOMBIA },
                    label = { Text(stringResource(R.string.account_bank_bancolombia)) }
                )
                FilterChip(selected = bank == null, onClick = {
                    bank = null
                }, label = { Text(stringResource(R.string.account_bank_other)) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                FilterChip(
                    selected = bank == SupportedBanks.NEQUI,
                    onClick = { bank = SupportedBanks.NEQUI },
                    label = { Text(stringResource(R.string.account_bank_nequi)) }
                )
                FilterChip(
                    selected = bank == SupportedBanks.NU,
                    onClick = { bank = SupportedBanks.NU },
                    label = { Text(stringResource(R.string.account_bank_nu)) }
                )
            }
            OutlinedTextField(
                value = last4,
                onValueChange = { last4 = it.filter(Char::isDigit).take(LAST4_LENGTH) },
                label = { Text(stringResource(R.string.account_last4)) },
                isError = errorCode == "LAST4",
                supportingText = { if (errorCode == "LAST4") Text(stringResource(R.string.error_last4)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (bank == SupportedBanks.BANCOLOMBIA) {
                OutlinedTextField(
                    value = debitCards,
                    onValueChange = {
                        debitCards = it.filter { ch -> ch.isDigit() || ch == ',' || ch == ' ' }.take(60)
                    },
                    label = { Text(stringResource(R.string.account_debit_card_last4)) },
                    isError = errorCode == "CARD_LAST4",
                    supportingText = {
                        Text(
                            stringResource(
                                if (errorCode ==
                                    "CARD_LAST4"
                                ) {
                                    R.string.error_debit_cards
                                } else {
                                    R.string.account_debit_card_hint
                                }
                            )
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = opening,
                onValueChange = { opening = it.take(MAX_AMOUNT_INPUT) },
                label = { Text(stringResource(R.string.account_opening)) },
                isError = openingMinor == null,
                supportingText = { if (openingMinor == null) Text(stringResource(R.string.error_opening)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            PickerButton(
                stringResource(R.string.account_opening_date),
                LedgerTime.displayDate(LocalDate.parse(date)),
                false,
                ""
            ) {
                picking = true
            }
        }
        if (errorCode == "NU_POSITIONS") {
            Text(stringResource(R.string.nu_change_bank), color = MaterialTheme.colorScheme.error)
        }
        errorCode?.takeIf { it !in setOf("LABEL", "LAST4", "CARD_LAST4", "NU_POSITIONS") }?.let {
            Text(errorText(it), color = MaterialTheme.colorScheme.error)
        }
        Button(
            enabled = openingMinor != null && !saving,
            onClick = {
                onSave(
                    AccountInput(
                        label,
                        type,
                        bank,
                        last4.ifEmpty {
                            null
                        },
                        openingMinor ?: 0L,
                        LocalDate.parse(date),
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
        if (existing != null) {
            TextButton(onClick = {
                if (existing.archived) onArchive(false) else askArchive = true
            }, enabled = !saving) {
                Text(stringResource(if (existing.archived) R.string.account_unarchive else R.string.account_archive))
            }
        }
    }
    if (askArchive) {
        AlertDialog(
            onDismissRequest = { askArchive = false },
            title = { Text(stringResource(R.string.account_archive_title)) },
            text = { Text(stringResource(R.string.account_archive_body)) },
            confirmButton = {
                TextButton(onClick = {
                    askArchive = false
                    onArchive(true)
                }) { Text(stringResource(R.string.account_archive)) }
            },
            dismissButton = {
                TextButton(onClick = { askArchive = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    if (picking) DateDialog(LocalDate.parse(date), { date = it.toString() }) { picking = false }
}

private const val MAX_LABEL_INPUT = 41
private const val LAST4_LENGTH = 4
private const val MAX_AMOUNT_INPUT = 24
