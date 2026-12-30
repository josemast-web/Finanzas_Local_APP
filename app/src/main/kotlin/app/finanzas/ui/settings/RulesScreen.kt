package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.RuleEntity
import app.finanzas.data.db.TagEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.MatchMode
import app.finanzas.domain.Money
import app.finanzas.domain.RuleActions
import app.finanzas.domain.RuleCondition
import app.finanzas.domain.RuleEngine
import app.finanzas.domain.RuleField
import app.finanzas.domain.RuleJson
import app.finanzas.domain.RuleOperator
import app.finanzas.ui.TrackUnsavedChanges
import app.finanzas.ui.components.CheckRow
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.SectionCard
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalSpacing.current.screenPadding),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
    ) {
        if (error) Text(stringResource(R.string.automation_failed), color = MaterialTheme.colorScheme.error)
        Button(onClick = vm::create, enabled = !busy) { Text(stringResource(R.string.rule_add)) }
        TextButton(onClick = vm::preview, enabled = !busy) { Text(stringResource(R.string.rule_preview)) }
        if (rules.isEmpty()) Text(stringResource(R.string.rules_empty))
        rules.forEach { rule ->
            SectionCard(rule.name) {
                Row {
                    val label = stringResource(R.string.rule_enabled, rule.name)
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { vm.toggle(rule) },
                        enabled = !busy,
                        modifier = Modifier.semantics { contentDescription = label }
                    )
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
            }
        }
        preview?.let { p ->
            SectionCard {
                Text(stringResource(R.string.rule_preview_count, p.rows.size))
                p.rows.forEach { tx ->
                    Text(
                        listOf(
                            tx.merchant ?: tx.description ?: stringResource(Labels.type(tx.type)),
                            LedgerTime.display(LedgerTime.fromStorage(tx.occurredAt)),
                            Money.signed(tx.type, tx.amountMinor)
                        ).joinToString(" · ")
                    )
                }
                Button(onClick = vm::apply, enabled = !busy && p.rows.isNotEmpty()) {
                    Text(stringResource(R.string.rule_apply))
                }
                TextButton(onClick = vm::cancelPreview) { Text(stringResource(R.string.cancel)) }
            }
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
    var name by rememberSaveable(rule.id) { mutableStateOf(rule.name) }
    var mode by rememberSaveable(rule.id) { mutableStateOf(MatchMode.valueOf(rule.matchMode)) }
    // Keyed so that removing one condition never moves another one's typed text.
    var drafts by rememberSaveable(rule.id) {
        mutableStateOf(
            runCatching { RuleJson.conditions(rule.conditionsJson) }.getOrDefault(emptyList())
                .mapIndexed { index, condition -> index to condition }
        )
    }
    val conditions = drafts.map { it.second }
    val initial = remember(rule.id) { runCatching { RuleJson.actions(rule.actionsJson) }.getOrDefault(RuleActions()) }
    var category by rememberSaveable(rule.id) { mutableStateOf(initial.categoryId) }
    var merchant by rememberSaveable(rule.id) { mutableStateOf(initial.merchant.orEmpty()) }
    var tagIds by rememberSaveable(rule.id) { mutableStateOf(initial.tagIds) }
    var exclusion by rememberSaveable(rule.id) { mutableStateOf(initial.excludeFromReports) }
    var pending by rememberSaveable(rule.id) { mutableStateOf(initial.forcePending) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalSpacing.current.screenPadding),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
    ) {
        OutlinedTextField(
            name,
            { name = it.take(MAX_NAME) },
            label = { Text(stringResource(R.string.rule_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Choice(
            stringResource(R.string.rule_mode),
            mode.name,
            listOf(
                "ALL" to stringResource(R.string.rule_all),
                "ANY" to stringResource(R.string.rule_any)
            )
        ) { mode = MatchMode.valueOf(it) }
        drafts.forEach { (id, condition) ->
            key(id) {
                ConditionEditor(
                    condition,
                    accounts,
                    { updated -> drafts = drafts.map { if (it.first == id) id to updated else it } },
                    { drafts = drafts.filter { it.first != id } }
                )
                HorizontalDivider()
            }
        }
        TextButton(onClick = {
            val next = (drafts.maxOfOrNull { it.first } ?: -1) + 1
            drafts = drafts + (next to RuleCondition(RuleField.MERCHANT, RuleOperator.CONTAINS, ""))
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
        OutlinedTextField(
            merchant,
            { merchant = it },
            label = { Text(stringResource(R.string.rule_merchant)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        tags.filter { !it.archived }.forEach { tag ->
            CheckRow(tag.name, tag.id in tagIds) { tagIds = if (it) tagIds + tag.id else tagIds - tag.id }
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
        CheckRow(stringResource(R.string.rule_pending), pending) { pending = it }
        val actions =
            RuleActions(category, app.finanzas.parser.MerchantName.normalize(merchant), tagIds, exclusion, pending)
        val draft = rule.copy(
            name = name.trim(),
            matchMode = mode.name,
            conditionsJson = RuleJson.encode(conditions),
            actionsJson = RuleJson.encode(actions)
        )
        val opened = rememberSaveable(rule.id) { draft }
        TrackUnsavedChanges(draft != opened)
        val ready = name.isNotBlank() &&
            conditions.isNotEmpty() &&
            conditions.all(RuleEngine::valid) &&
            actions != RuleActions()
        if (!ready) Text(stringResource(R.string.rule_save_help), style = MaterialTheme.typography.bodySmall)
        Button(onClick = { onSave(draft) }, enabled = !busy && ready) { Text(stringResource(R.string.save)) }
        TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.cancel)) }
    }
}

private const val MAX_NAME = 60
