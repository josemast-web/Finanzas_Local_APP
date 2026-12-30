package app.finanzas.ui.ledger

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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import app.finanzas.R
import app.finanzas.data.MovementInput
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.TransactionEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.parser.ManualAmount
import app.finanzas.parser.TxType
import app.finanzas.ui.TrackUnsavedChanges
import app.finanzas.ui.components.ChoiceDialog
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.SectionCard
import app.finanzas.ui.components.errorText
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private val CREATE_TYPES = listOf(TxType.EXPENSE, TxType.INCOME, TxType.TRANSFER_OUT, TxType.REFUND)
private val EDIT_TYPES = listOf(TxType.EXPENSE, TxType.INCOME, TxType.REFUND, TxType.TRANSFER_OUT, TxType.TRANSFER_IN)

/** F05 manual entry and the edit form (also "Editar y confirmar" from Pendientes). */
@Composable
fun MovementFormScreen(
    existing: TransactionEntity?,
    initialTime: LocalDateTime?,
    initialType: TxType?,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    saving: Boolean,
    errorCode: String?,
    onSave: (MovementInput) -> Unit,
    modifier: Modifier = Modifier,
    tags: List<app.finanzas.data.db.TagEntity> = emptyList(),
    existingTagIds: Set<String> = emptySet()
) {
    val spacing = LocalSpacing.current
    val creating = existing == null
    val start = existing?.let { LedgerTime.fromStorage(it.occurredAt) } ?: initialTime ?: LedgerTime.nowLocal()
    var type by rememberSaveable { mutableStateOf(existing?.type ?: initialType ?: TxType.EXPENSE) }
    var accountId by rememberSaveable { mutableStateOf(existing?.accountId ?: accounts.singleOrNull()?.id) }
    var toAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var amount by rememberSaveable { mutableStateOf(existing?.let { Money.editable(it.amountMinor) } ?: "") }
    var date by rememberSaveable { mutableStateOf(start.toLocalDate().toString()) }
    var time by rememberSaveable { mutableStateOf(start.toLocalTime().withSecond(0).withNano(0).toString()) }
    var categoryId by rememberSaveable { mutableStateOf(existing?.categoryId) }
    var merchant by rememberSaveable { mutableStateOf(existing?.merchant.orEmpty()) }
    var tagIds by rememberSaveable { mutableStateOf(existingTagIds) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Picker?>(null) }

    val snapshot = listOf(
        type.name,
        accountId,
        toAccountId,
        amount,
        date,
        time,
        categoryId,
        merchant,
        tagIds.sorted().joinToString(),
        note
    )
    val initial = rememberSaveable { snapshot }
    TrackUnsavedChanges(snapshot != initial)

    val parsedAmount = ManualAmount.toMinorUnits(amount)
    val isTransfer = type == TxType.TRANSFER_OUT || type == TxType.TRANSFER_IN
    val counterAccountLabel = if (type == TxType.TRANSFER_IN) R.string.field_from_account else R.string.field_to_account
    val active = accounts.filter { !it.archived }
    val categoryOptions = categories.filter { !it.archived && it.kind in kindsFor(type) }
    val errors = FormErrors(
        amount = parsedAmount == null,
        account = accountId == null,
        toAccount = isTransfer && (toAccountId == null || toAccountId == accountId),
        note = note.length > MAX_NOTE
    )

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        if (active.isEmpty()) {
            Text(stringResource(R.string.need_account), color = MaterialTheme.colorScheme.error)
            return@Column
        }
        SectionCard {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.take(MAX_AMOUNT_INPUT) },
                label = { Text(stringResource(R.string.field_amount)) },
                singleLine = true,
                isError = showErrors && errors.amount,
                supportingText = { if (showErrors && errors.amount) Text(stringResource(R.string.error_amount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Text(stringResource(R.string.field_type), style = MaterialTheme.typography.titleMedium)
            (if (creating) CREATE_TYPES else EDIT_TYPES).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                    pair.forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = {
                                type = option
                                if (categoryId != null &&
                                    categories.none { it.id == categoryId && it.kind in kindsFor(option) }
                                ) {
                                    categoryId = null
                                }
                            },
                            label = {
                                Text(
                                    stringResource(
                                        if (creating &&
                                            option == TxType.TRANSFER_OUT
                                        ) {
                                            R.string.type_transfer
                                        } else {
                                            Labels.type(option)
                                        }
                                    )
                                )
                            }
                        )
                    }
                }
            }
            PickerButton(
                stringResource(R.string.field_account),
                active.firstOrNull { it.id == accountId }?.label ?: accounts.firstOrNull { it.id == accountId }?.label,
                showErrors && errors.account,
                stringResource(R.string.error_account)
            ) { picker = Picker.ACCOUNT }
            if (isTransfer) {
                PickerButton(
                    stringResource(counterAccountLabel),
                    active.firstOrNull { it.id == toAccountId }?.label,
                    showErrors && errors.toAccount,
                    stringResource(R.string.error_to_account)
                ) { picker = Picker.TO_ACCOUNT }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                OutlinedButton(onClick = {
                    picker = Picker.DATE
                }, modifier = Modifier.weight(1f).heightIn(min = spacing.xxxl)) {
                    Text(stringResource(R.string.field_date) + ": " + LedgerTime.displayDate(LocalDate.parse(date)))
                }
                OutlinedButton(onClick = {
                    picker = Picker.TIME
                }, modifier = Modifier.weight(1f).heightIn(min = spacing.xxxl)) {
                    Text(stringResource(R.string.field_time) + ": " + time)
                }
            }
            if (!isTransfer && type != TxType.TRANSFER_IN && type != TxType.TRANSFER_OUT) {
                PickerButton(
                    stringResource(R.string.field_category),
                    categories.firstOrNull { it.id == categoryId }?.name ?: stringResource(R.string.no_category),
                    false,
                    ""
                ) { picker = Picker.CATEGORY }
            }
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it.take(120) },
                label = { Text(stringResource(R.string.field_merchant)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (tags.any { !it.archived || it.id in tagIds }) {
                TagSelector(tags, tagIds) { id -> tagIds = tagIds.toggle(id) }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.filterNot(Char::isISOControl).take(MAX_NOTE + 1) },
                label = { Text(stringResource(R.string.field_note)) },
                isError = errors.note,
                supportingText = { if (errors.note) Text(stringResource(R.string.error_note)) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        errorCode?.let { Text(errorText(it), color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !saving,
            onClick = {
                showErrors = true
                val account = accountId
                if (!errors.any && parsedAmount != null && account != null) {
                    onSave(
                        MovementInput(
                            type = type,
                            accountId = account,
                            toAccountId = toAccountId.takeIf { isTransfer },
                            amountMinor = parsedAmount,
                            occurredAt = LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time)),
                            categoryId = categoryId.takeIf { !isTransfer },
                            note = note.trim().ifEmpty { null },
                            merchant = merchant, tagIds = tagIds
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier.heightIn(max = spacing.xl)
                )
            } else {
                Text(stringResource(R.string.save))
            }
        }
    }

    when (picker) {
        Picker.ACCOUNT -> ChoiceDialog(stringResource(R.string.field_account), active, { it.label }, {
            accountId = it.id
            picker = null
        }) { picker = null }
        Picker.TO_ACCOUNT -> ChoiceDialog(
            stringResource(counterAccountLabel),
            active.filter {
                it.id != accountId
            },
            { it.label },
            {
                toAccountId = it.id
                picker = null
            }
        ) { picker = null }
        Picker.CATEGORY -> ChoiceDialog(
            stringResource(R.string.field_category),
            listOf<CategoryEntity?>(null) + categoryOptions,
            {
                it?.name ?: stringResource(R.string.no_category)
            },
            {
                categoryId = it?.id
                picker = null
            }
        ) { picker = null }
        Picker.DATE -> DateDialog(LocalDate.parse(date), { date = it.toString() }) { picker = null }
        Picker.TIME -> TimeDialog(LocalTime.parse(time), { time = it.toString() }) { picker = null }
        null -> Unit
    }
}

private enum class Picker { ACCOUNT, TO_ACCOUNT, CATEGORY, DATE, TIME }

private data class FormErrors(val amount: Boolean, val account: Boolean, val toAccount: Boolean, val note: Boolean) {
    val any: Boolean get() = amount || account || toAccount || note
}

private fun kindsFor(type: TxType): Set<CategoryKind> = when (type) {
    TxType.INCOME -> setOf(CategoryKind.INCOME, CategoryKind.ANY)
    TxType.EXPENSE, TxType.REFUND -> setOf(CategoryKind.EXPENSE, CategoryKind.ANY)
    TxType.TRANSFER_OUT, TxType.TRANSFER_IN, TxType.ADJUSTMENT -> emptySet()
}

private const val MAX_NOTE = 200
private const val MAX_AMOUNT_INPUT = 24
