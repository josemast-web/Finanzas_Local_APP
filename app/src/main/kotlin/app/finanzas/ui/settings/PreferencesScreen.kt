package app.finanzas.ui.settings

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import app.finanzas.R
import app.finanzas.capture.PlatformCapture
import app.finanzas.domain.Appearance
import app.finanzas.domain.Money
import app.finanzas.domain.MonthlyTime
import app.finanzas.domain.ServiceBill
import app.finanzas.domain.SpendingLimits
import app.finanzas.domain.UserOptions
import app.finanzas.parser.ManualAmount
import app.finanzas.ui.TrackUnsavedChanges
import app.finanzas.ui.components.label
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalTime
import kotlinx.coroutines.launch

@Composable
fun PreferencesScreen(stored: UserOptions, save: suspend (UserOptions) -> Boolean) {
    val spacing = LocalSpacing.current
    var draft by rememberSaveable(stored) { mutableStateOf(stored) }
    TrackUnsavedChanges(draft != stored)
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var reset by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val change: (UserOptions) -> Unit = {
        draft = it
        message = null
    }
    Column(Modifier.fillMaxSize().padding(horizontal = spacing.screenPadding)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            androidx.compose.runtime.key(reset) {
                GeneralPreferences(draft, change)
                LimitsEditor(draft.spending) { change(draft.copy(spending = it)) }
                Text(stringResource(R.string.pref_schedule), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.pref_schedule_info), style = MaterialTheme.typography.bodyMedium)
                MonthlyEditor(R.string.pref_salary, draft.salary) { change(draft.copy(salary = it)) }
                ServiceBill.entries.forEach { service ->
                    MonthlyEditor(service.label(), draft.services.getValue(service)) { timing ->
                        change(draft.copy(services = draft.services + (service to timing)))
                    }
                }
                PreferenceCard(R.string.pref_nu) {
                    NumberField(R.string.pref_margin, draft.marginDays, 0..UserOptions.MAX_MARGIN) {
                        change(draft.copy(marginDays = it))
                    }
                    Text(stringResource(R.string.pref_nu_info), style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = {
                reset = !reset
                change(UserOptions())
            }, enabled = !busy) {
                Text(stringResource(R.string.pref_defaults))
            }
        }
        if (!draft.valid()) {
            Text(stringResource(R.string.pref_error), color = MaterialTheme.colorScheme.error)
        } else {
            message?.let { Text(stringResource(it)) }
        }
        Button(
            enabled = !busy && draft.valid() && draft != stored,
            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.s),
            onClick = {
                busy = true
                val value = draft
                scope.launch {
                    try {
                        message = if (save(value)) R.string.pref_saved else R.string.pref_failed
                    } finally {
                        busy = false
                    }
                }
            }
        ) { Text(stringResource(R.string.save)) }
    }
}

@Composable
private fun GeneralPreferences(value: UserOptions, change: (UserOptions) -> Unit) {
    PreferenceCard(R.string.pref_screen) {
        OptionsRow(
            listOf(R.string.pref_system, R.string.pref_light, R.string.pref_dark).map { stringResource(it) },
            value.appearance.ordinal
        ) { change(value.copy(appearance = Appearance.entries[it])) }
        Toggle(R.string.pref_hide, value.hideFigures) { change(value.copy(hideFigures = it)) }
        Text(stringResource(R.string.pref_view))
        OptionsRow(
            listOf(R.string.view_list, R.string.view_calendar, R.string.view_payees).map { stringResource(it) },
            value.movementView
        ) { change(value.copy(movementView = it)) }
        Text(stringResource(R.string.pref_sms))
        OptionsRow(UserOptions.HISTORY.map(Int::toString), UserOptions.HISTORY.indexOf(value.historyMonths)) {
            change(value.copy(historyMonths = UserOptions.HISTORY[it]))
        }
    }
}

@Composable
private fun OptionsRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)) {
        labels.forEachIndexed { index, label ->
            FilterChip(selected = index == selected, onClick = { onSelect(index) }, label = { Text(label) })
        }
    }
}

@Composable
private fun LimitsEditor(value: SpendingLimits, change: (SpendingLimits) -> Unit) {
    val context = LocalContext.current
    PreferenceCard(R.string.limit_channel) {
        Toggle(R.string.pref_enabled, value.enabled) { change(value.copy(enabled = it)) }
        Text(stringResource(R.string.pref_limit_info), style = MaterialTheme.typography.bodySmall)
        NumberField(R.string.pref_start, value.startDay, 1..MonthlyTime.LAST_DAY) { change(value.copy(startDay = it)) }
        value.levels.forEachIndexed { index, amount ->
            AmountField(stringResource(R.string.pref_limit, index + 1), amount, false) { next ->
                change(value.copy(levels = value.levels.toMutableList().also { it[index] = next ?: 0L }))
            }
        }
        if (!value.valid()) Text(stringResource(R.string.pref_order), color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { PlatformCapture.openSpendingSound(context) }) {
            Text(stringResource(R.string.pref_sound))
        }
    }
}

@Composable
private fun MonthlyEditor(title: Int, value: MonthlyTime, change: (MonthlyTime) -> Unit) {
    val context = LocalContext.current
    PreferenceCard(title) {
        Toggle(R.string.pref_enabled, value.enabled) { change(value.copy(enabled = it)) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
        ) {
            NumberField(R.string.pref_day, value.day, 1..MonthlyTime.LAST_DAY, Modifier.weight(1f)) {
                change(value.copy(day = it))
            }
            OutlinedButton(onClick = {
                TimePickerDialog(
                    context,
                    { _, hour, minute -> change(value.copy(time = LocalTime.of(hour, minute))) },
                    value.time.hour,
                    value.time.minute,
                    true
                ).show()
            }) { Text(stringResource(R.string.pref_time, value.time.toString())) }
        }
        AmountField(stringResource(R.string.pref_expected), value.expectedMinor, true) {
            change(value.copy(expectedMinor = it))
        }
    }
}

@Composable
private fun PreferenceCard(title: Int, content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalSpacing.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Toggle(label: Int, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = LocalSpacing.current.xxxl)
            .toggleable(enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(enabled, onCheckedChange = null)
    }
}

@Composable
private fun NumberField(
    label: Int,
    number: Int,
    range: IntRange,
    modifier: Modifier = Modifier,
    change: (Int) -> Unit
) {
    OutlinedTextField(
        value = if (number < 0) "" else number.toString(),
        onValueChange = { raw ->
            if (raw.length <= 2 && raw.all(Char::isDigit)) change(raw.toIntOrNull() ?: -1)
        },
        label = { Text(stringResource(label)) },
        modifier = modifier.fillMaxWidth(),
        isError = number !in range,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

@Composable
private fun AmountField(label: String, amount: Long?, optional: Boolean, change: (Long?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(amount?.takeIf { it > 0 }?.let(Money::editable).orEmpty()) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            change(if (optional && text.isBlank()) null else ManualAmount.toMinorUnits(text) ?: 0L)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        isError = amount == 0L,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}
