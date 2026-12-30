package app.finanzas.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.finanzas.R
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.PayrollReminder
import app.finanzas.ui.theme.LocalSpacing
import app.finanzas.util.BogotaTime
import java.time.LocalDate
import java.time.YearMonth

/** Payroll notice on Resumen (docs/12 F19); stays until the owner answers or the window ends. */
@Composable
fun PayrollNotice(doneMonth: YearMonth?, visible: Boolean, onRegister: () -> Unit, onDone: () -> Unit) {
    var today by remember { mutableStateOf(LocalDate.now(BogotaTime.ZONE)) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now(BogotaTime.ZONE)
        onPauseOrDispose { }
    }
    val rule = app.finanzas.ui.theme.LocalOptions.current.salary
    val due = PayrollReminder.pending(today, doneMonth, rule) ?: return
    val spacing = LocalSpacing.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.payroll_notice_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.payroll_notice_body, LedgerTime.displayDate(due)),
                style = MaterialTheme.typography.bodyMedium
            )
            if (visible) rule.expectedMinor?.let { Text(app.finanzas.domain.Money.format(it)) }
            Button(onClick = onRegister, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)) {
                Text(stringResource(R.string.payroll_notice_register))
            }
            TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)) {
                Text(stringResource(R.string.payroll_notice_done))
            }
        }
    }
}
