package app.finanzas.ui.planning

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.domain.StatementDate
import app.finanzas.domain.StatementDirection
import app.finanzas.domain.StatementFile
import app.finanzas.domain.StatementMapping
import app.finanzas.parser.AmountFormat
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun StatementScreen(
    accounts: List<AccountEntity>,
    vm: StatementViewModel = viewModel(factory = StatementViewModel.Factory)
) {
    val state by vm.state.collectAsStateWithLifecycle()
    DisposableEffect(vm) { onDispose { vm.reset() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.open(uri)
    }
    val spacing = LocalSpacing.current
    val review = state.review
    val draft = state.draft
    if (review != null && draft != null) {
        StatementResults(review, draft.period, state, vm::commit) { vm.account(draft.accountId) }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.s)
    ) {
        item {
            PlanningPicker(
                R.string.statement_account,
                state.accountId,
                accounts.associate {
                    it.id to it.label
                },
                vm::account
            )
        }
        if (state.accountId != null) {
            item {
                Button(
                    enabled = !state.busy,
                    onClick = {
                        picker.launch(
                            arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")
                        )
                    }
                ) { Text(stringResource(R.string.statement_open)) }
                Text(stringResource(R.string.statement_csv_help))
            }
        }
        val saved = state.saved
        if (saved != null) item { Text(stringResource(R.string.statement_saved, saved.created, saved.matched)) }
        state.error?.let { error -> item { WarningBanner(statementErrorText(error)) } }
        val file = state.file
        if (state.busy) item { LoadingContent() }
        if (file != null) {
            item {
                StatementMappingForm(file, state.mapping, state.busy, vm::preview)
            }
        }
    }
}

@Composable
private fun StatementMappingForm(
    file: StatementFile,
    profile: StatementMapping?,
    busy: Boolean,
    onPreview: (StatementMapping, String, String) -> Unit
) {
    val saved = profile?.takeIf { it.valid(file.width) }
    var fields by remember(file, saved) { mutableStateOf(MappingFields.from(saved)) }
    var periodStart by remember(file) { mutableStateOf("") }
    var periodEnd by remember(file) { mutableStateOf("") }
    val columns = file.headers.mapIndexed { i, header ->
        i to stringResource(R.string.statement_column, i + 1, header.orEmpty())
    }.toMap()
    val mapping = fields.mapping()

    Column(verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)) {
        val delimiter = when (file.delimiter) {
            ';' -> R.string.statement_semicolon
            ',' -> R.string.statement_comma
            else -> R.string.statement_tab
        }
        Text(stringResource(R.string.statement_detected, stringResource(delimiter)))
        PlanningPicker(R.string.statement_date, fields.date, columns) { fields = fields.copy(date = it) }
        PlanningPicker(R.string.statement_description, fields.description, columns) {
            fields =
                fields.copy(description = it)
        }
        PlanningPicker(
            R.string.statement_direction,
            fields.direction,
            mapOf(
                StatementDirection.POSITIVE_CREDIT to stringResource(R.string.statement_positive_credit),
                StatementDirection.POSITIVE_DEBIT to stringResource(R.string.statement_positive_debit),
                StatementDirection.DEBIT_CREDIT to stringResource(R.string.statement_debit_credit)
            )
        ) { fields = fields.copy(direction = it) }
        if (fields.direction != null) {
            val separate = fields.direction == StatementDirection.DEBIT_CREDIT
            PlanningPicker(
                if (separate) R.string.statement_debit else R.string.statement_amount,
                fields.amount,
                columns
            ) {
                fields = fields.copy(amount = it)
            }
            if (separate) {
                PlanningPicker(R.string.statement_credit, fields.credit, columns) { fields = fields.copy(credit = it) }
            }
        }
        PlanningPicker(
            R.string.statement_date_format,
            fields.dateFormat,
            StatementDate.entries.associateWith { it.pattern.replace("uuuu", "aaaa") }
        ) { fields = fields.copy(dateFormat = it) }
        PlanningPicker(
            R.string.statement_amount_format,
            fields.amountFormat,
            mapOf(AmountFormat.CO to "1.234,56", AmountFormat.US to "1,234.56")
        ) { fields = fields.copy(amountFormat = it) }
        Text(stringResource(R.string.statement_period_help))
        OutlinedTextField(
            periodStart,
            { periodStart = it },
            label = { Text(stringResource(R.string.statement_period_start)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            periodEnd,
            { periodEnd = it },
            label = { Text(stringResource(R.string.statement_period_end)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(
            enabled = !busy && mapping?.valid(file.width) == true,
            onClick = { mapping?.let { onPreview(it, periodStart, periodEnd) } }
        ) { Text(stringResource(R.string.statement_compare)) }
    }
}

private data class MappingFields(
    val date: Int? = null,
    val description: Int? = null,
    val amount: Int? = null,
    val credit: Int? = null,
    val dateFormat: StatementDate? = null,
    val amountFormat: AmountFormat? = null,
    val direction: StatementDirection? = null
) {
    fun mapping(): StatementMapping? {
        if (date == null || description == null || amount == null) return null
        if (dateFormat == null || amountFormat == null || direction == null) return null
        val separateCredit = credit.takeIf { direction == StatementDirection.DEBIT_CREDIT }
        return StatementMapping(date, description, amount, separateCredit, dateFormat, amountFormat, direction)
    }

    companion object {
        fun from(mapping: StatementMapping?) = mapping?.let {
            MappingFields(
                it.dateColumn,
                it.descriptionColumn,
                it.amountColumn,
                it.creditColumn,
                it.dateFormat,
                it.amountFormat,
                it.direction
            )
        } ?: MappingFields()
    }
}

@Composable
internal fun <T> PlanningPicker(@StringRes label: Int, selected: T?, options: Map<T, String>, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(label))
        OutlinedButton(onClick = { open = true }, enabled = options.isNotEmpty()) {
            Text(options[selected] ?: stringResource(R.string.planning_select))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    open = false
                    onSelect(value)
                })
            }
        }
    }
}

@Composable
internal fun statementErrorText(error: StatementError): String = when (error) {
    StatementError.File -> stringResource(R.string.statement_bad_file)
    StatementError.Mapping -> stringResource(R.string.statement_bad_mapping)
    StatementError.Period -> stringResource(R.string.statement_bad_period)
    StatementError.Duplicate -> stringResource(R.string.statement_duplicate)
    StatementError.Stale -> stringResource(R.string.statement_stale)
    StatementError.Storage -> stringResource(R.string.planning_error)
    is StatementError.Row -> stringResource(R.string.statement_bad_row, error.number)
}
