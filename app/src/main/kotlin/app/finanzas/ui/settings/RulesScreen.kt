package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.RuleEntity
import app.finanzas.data.db.TagEntity
import app.finanzas.domain.MatchMode
import app.finanzas.domain.RuleActions
import app.finanzas.domain.RuleCondition
import app.finanzas.domain.RuleEngine
import app.finanzas.domain.RuleField
import app.finanzas.domain.RuleJson
import app.finanzas.domain.RuleOperator
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun RulesScreen(
    vm: AutomationViewModel,
    categories: List<CategoryEntity>,
    tags: List<TagEntity>,
    accounts: List<AccountEntity>
) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    val editing by vm.editing.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<RuleEntity?>(null) }
    val current = editing
    if (current != null) {
        RuleEditor(current, categories, tags, accounts, busy, vm::save, vm::cancelEdit)
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalSpacing.current.screenPadding)) {
        if (error) Text(stringResource(R.string.automation_failed), color = MaterialTheme.colorScheme.error)
        Button(onClick = vm::create, enabled = !busy) { Text(stringResource(R.string.rule_add)) }
        TextButton(onClick = vm::preview, enabled = !busy) { Text(stringResource(R.string.rule_preview)) }
        if (rules.isEmpty()) Text(stringResource(R.string.rules_empty))
        rules.forEach { rule ->
            Text(rule.name, style = MaterialTheme.typography.titleMedium)
            Row {
                Switch(checked = rule.enabled, onCheckedChange = { vm.toggle(rule) }, enabled = !busy)
                TextButton(onClick = { vm.edit(rule) }, enabled = !busy) { Text(stringResource(R.string.edit)) }
                TextButton(onClick = { deleting = rule }, enabled = !busy) { Text(stringResource(R.string.delete)) }
            }
            Row {
                TextButton(onClick = {
                    vm.move(rule.id, -1)
                }, enabled = !busy) { Text(stringResource(R.string.rule_up)) }
                TextButton(onClick = {
                    vm.move(rule.id, 1)
                }, enabled = !busy) { Text(stringResource(R.string.rule_down)) }
            }
            HorizontalDivider()
        }
        preview?.let { p ->
            Text(stringResource(R.string.rule_preview_count, p.rows.size))
            p.rows.forEach { tx -> Text("${tx.merchant ?: tx.description.orEmpty()} - ${tx.occurredAt}") }
            Button(onClick = vm::apply, enabled = !busy && p.rows.isNotEmpty()) {
                Text(stringResource(R.string.rule_apply))
            }
            TextButton(onClick = vm::cancelPreview) { Text(stringResource(R.string.cancel)) }
        }
    }
    deleting?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(rule.name) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(rule.id)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun RuleEditor(
    rule: RuleEntity,
    categories: List<CategoryEntity>,
    tags: List<TagEntity>,
    accounts: List<AccountEntity>,
    busy: Boolean,
    onSave: (RuleEntity) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember(rule.id) { mutableStateOf(rule.name) }
    var mode by remember(rule.id) { mutableStateOf(MatchMode.valueOf(rule.matchMode)) }
    var conditions by remember(rule.id) {
        mutableStateOf(runCatching { RuleJson.conditions(rule.conditionsJson) }.getOrDefault(emptyList()))
    }
    val initial = remember(rule.id) { runCatching { RuleJson.actions(rule.actionsJson) }.getOrDefault(RuleActions()) }
    var category by remember(rule.id) { mutableStateOf(initial.categoryId) }
    var merchant by remember(rule.id) { mutableStateOf(initial.merchant.orEmpty()) }
    var tagIds by remember(rule.id) { mutableStateOf(initial.tagIds) }
    var exclusion by remember(rule.id) { mutableStateOf(initial.excludeFromReports) }
    var pending by remember(rule.id) { mutableStateOf(initial.forcePending) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalSpacing.current.screenPadding)) {
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.rule_name)) })
        Choice(
            stringResource(R.string.rule_mode),
            mode.name,
            listOf(
                "ALL" to stringResource(R.string.rule_all),
                "ANY" to stringResource(R.string.rule_any)
            )
        ) { mode = MatchMode.valueOf(it) }
        conditions.forEachIndexed { index, condition ->
            ConditionEditor(
                condition,
                accounts,
                { updated ->
                    conditions =
                        conditions.toMutableList().also { it[index] = updated }
                },
                { conditions = conditions.filterIndexed { i, _ -> i != index } }
            )
        }
        TextButton(onClick = {
            conditions = conditions + RuleCondition(RuleField.MERCHANT, RuleOperator.CONTAINS, "")
        }) {
            Text(stringResource(R.string.rule_add_condition))
        }
        Text(stringResource(R.string.rule_actions), style = MaterialTheme.typography.titleMedium)
        Choice(
            stringResource(R.string.rule_category),
            category.orEmpty(),
            listOf("" to stringResource(R.string.rule_unchanged)) +
                categories.filter { !it.archived }.map { it.id to it.name }
        ) { category = it.ifEmpty { null } }
        OutlinedTextField(merchant, { merchant = it }, label = { Text(stringResource(R.string.rule_merchant)) })
        tags.filter { !it.archived }.forEach { tag ->
            Row {
                Checkbox(tag.id in tagIds, { tagIds = if (it) tagIds + tag.id else tagIds - tag.id })
                Text(tag.name)
            }
        }
        Choice(
            stringResource(R.string.exclude_reports),
            exclusion?.toString().orEmpty(),
            listOf(
                "" to stringResource(R.string.rule_unchanged),
                "true" to stringResource(R.string.exclude_reports),
                "false" to stringResource(R.string.include_reports)
            )
        ) { exclusion = it.toBooleanStrictOrNull() }
        Row {
            Checkbox(pending, { pending = it })
            Text(stringResource(R.string.rule_pending))
        }
        val actions =
            RuleActions(category, app.finanzas.parser.MerchantName.normalize(merchant), tagIds, exclusion, pending)
        Button(
            onClick = {
                onSave(
                    rule.copy(
                        name = name.trim(),
                        matchMode = mode.name,
                        conditionsJson = RuleJson.encode(conditions),
                        actionsJson = RuleJson.encode(actions)
                    )
                )
            },
            enabled = !busy &&
                name.isNotBlank() &&
                name.length <= 60 &&
                conditions.isNotEmpty() &&
                conditions.all(RuleEngine::valid) &&
                actions != RuleActions()
        ) { Text(stringResource(R.string.save)) }
        TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun ConditionEditor(
    c: RuleCondition,
    accounts: List<AccountEntity>,
    onChange: (RuleCondition) -> Unit,
    onDelete: () -> Unit
) {
    Choice(
        stringResource(R.string.rule_field),
        c.field.name,
        RuleField.entries.map {
            it.name to
                stringResource(fieldLabel(it))
        }
    ) {
        val field = RuleField.valueOf(it)
        onChange(c.copy(field = field, operator = operators(field).first(), value = ""))
    }
    Choice(
        stringResource(R.string.rule_operator),
        c.operator.name,
        operators(c.field).map {
            it.name to
                stringResource(operatorLabel(it))
        }
    ) {
        onChange(c.copy(operator = RuleOperator.valueOf(it)))
    }
    when (c.field) {
        RuleField.ACCOUNT -> Choice(
            stringResource(R.string.rule_value),
            c.value,
            accounts.map {
                it.id to it.label
            }
        ) { onChange(c.copy(value = it)) }
        RuleField.TYPE -> Choice(
            stringResource(R.string.rule_value),
            c.value,
            app.finanzas.parser.TxType.entries.map {
                it.name to stringResource(app.finanzas.ui.components.Labels.type(it))
            }
        ) { onChange(c.copy(value = it)) }
        RuleField.SOURCE -> Choice(
            stringResource(R.string.rule_value),
            c.value,
            listOf(
                "SMS" to "SMS",
                "NOTIFICATION" to stringResource(R.string.rule_notification)
            )
        ) { onChange(c.copy(value = it)) }
        RuleField.BANK -> Choice(
            stringResource(R.string.rule_value),
            c.value,
            listOf(
                "bancolombia" to "Bancolombia",
                "nequi" to "Nequi",
                "nu" to "Nu"
            )
        ) { onChange(c.copy(value = it)) }
        else -> OutlinedTextField(
            c.value,
            {
                onChange(c.copy(value = it))
            },
            label = { Text(stringResource(R.string.rule_value)) },
            supportingText = { Text(stringResource(R.string.rule_value_help)) }
        )
    }
    TextButton(onClick = onDelete) { Text(stringResource(R.string.rule_remove_condition)) }
}

@Composable
private fun Choice(label: String, selected: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = {
            expanded = true
        }) { Text("$label: ${options.firstOrNull { it.first == selected }?.second.orEmpty()}") }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { (id, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    onPick(id)
                    expanded =
                        false
                })
            }
        }
    }
}

private fun operators(field: RuleField): List<RuleOperator> = when (field) {
    RuleField.MERCHANT, RuleField.DESCRIPTION -> listOf(
        RuleOperator.EQUALS,
        RuleOperator.CONTAINS,
        RuleOperator.STARTS_WITH
    )
    RuleField.AMOUNT, RuleField.DAY_OF_MONTH -> listOf(RuleOperator.MIN, RuleOperator.MAX, RuleOperator.RANGE)
    RuleField.DAY_OF_WEEK -> listOf(RuleOperator.IN)
    else -> listOf(RuleOperator.EQUALS)
}
private fun fieldLabel(f: RuleField): Int = when (f) {
    RuleField.MERCHANT -> R.string.rule_field_merchant
    RuleField.DESCRIPTION -> R.string.rule_field_description
    RuleField.AMOUNT -> R.string.rule_field_amount
    RuleField.TYPE -> R.string.rule_field_type
    RuleField.ACCOUNT -> R.string.rule_field_account
    RuleField.SOURCE -> R.string.rule_field_source
    RuleField.BANK -> R.string.rule_field_bank
    RuleField.DAY_OF_MONTH -> R.string.rule_field_day
    RuleField.DAY_OF_WEEK -> R.string.rule_field_weekday
}
private fun operatorLabel(o: RuleOperator): Int = when (o) {
    RuleOperator.EQUALS -> R.string.rule_equals
    RuleOperator.CONTAINS -> R.string.rule_contains
    RuleOperator.STARTS_WITH -> R.string.rule_starts
    RuleOperator.MIN -> R.string.rule_min
    RuleOperator.MAX -> R.string.rule_max
    RuleOperator.IN -> R.string.rule_in
    RuleOperator.RANGE -> R.string.rule_range
}
