package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.domain.RuleCondition
import app.finanzas.domain.RuleEngine
import app.finanzas.domain.RuleField
import app.finanzas.domain.RuleOperator
import app.finanzas.domain.RuleValueText
import app.finanzas.ui.theme.LocalSpacing
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun ConditionEditor(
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
        RuleField.AMOUNT, RuleField.DAY_OF_MONTH -> BoundsFields(c, onChange)
        RuleField.DAY_OF_WEEK -> WeekdayChips(c.value) { onChange(c.copy(value = it)) }
        RuleField.MERCHANT, RuleField.DESCRIPTION -> OutlinedTextField(
            c.value,
            { onChange(c.copy(value = it)) },
            label = { Text(stringResource(R.string.rule_value)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
    TextButton(onClick = onDelete) { Text(stringResource(R.string.rule_remove_condition)) }
}

@Composable
internal fun Choice(label: String, selected: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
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

/** Pesos or days, one field per bound. The stored value keeps its minor-unit format. */
@Composable
private fun BoundsFields(c: RuleCondition, onChange: (RuleCondition) -> Unit) {
    var texts by rememberSaveable(c.field, c.operator) { mutableStateOf(RuleValueText.toTexts(c)) }
    val label = if (c.field == RuleField.AMOUNT) R.string.rule_value_pesos else R.string.rule_value_day
    texts.forEachIndexed { index, text ->
        val valid = RuleEngine.valid(
            RuleCondition(c.field, RuleOperator.MIN, RuleValueText.toStored(c.field, listOf(text)))
        )
        OutlinedTextField(
            text,
            { typed ->
                texts = texts.toMutableList().also { it[index] = typed.take(MAX_BOUND_TEXT) }
                onChange(c.copy(value = RuleValueText.toStored(c.field, texts)))
            },
            label = {
                val base = stringResource(label)
                Text(
                    if (texts.size == 1) {
                        base
                    } else {
                        stringResource(if (index == 0) R.string.rule_from else R.string.rule_to, base)
                    }
                )
            },
            isError = text.isNotBlank() && !valid,
            supportingText = {
                if (text.isNotBlank() && !valid) {
                    Text(
                        stringResource(
                            if (c.field == RuleField.AMOUNT) R.string.error_amount else R.string.rule_day_error
                        )
                    )
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun WeekdayChips(value: String, onChange: (String) -> Unit) {
    val selected = value.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    val locale = remember { Locale.forLanguageTag("es-CO") }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)) {
        DayOfWeek.entries.forEach { day ->
            FilterChip(
                selected = day.value in selected,
                onClick = {
                    val next = if (day.value in selected) selected - day.value else selected + day.value
                    onChange(next.sorted().joinToString(","))
                },
                label = { Text(day.getDisplayName(TextStyle.SHORT, locale).trimEnd('.')) }
            )
        }
    }
}

private const val MAX_BOUND_TEXT = 24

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
