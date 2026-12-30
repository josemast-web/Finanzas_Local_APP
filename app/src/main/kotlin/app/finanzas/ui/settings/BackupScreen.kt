package app.finanzas.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.backup.BackupService
import app.finanzas.backup.BackupSummary
import app.finanzas.domain.LedgerTime
import app.finanzas.ui.DeviceSecurity
import app.finanzas.ui.components.SectionCard
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

/** F09-F11. Passphrases live in remember (not saved state) and are cleared after use. */
@Composable
fun BackupScreen(vm: BackupViewModel = viewModel(factory = BackupViewModel.Factory)) {
    val spacing = LocalSpacing.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var restorePass by remember { mutableStateOf("") }
    var confirmReplace by remember { mutableStateOf(false) }
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) vm.export(uri, pass.toCharArray())
            pass = ""
            pass2 = ""
        }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepare(uri, restorePass.toCharArray())
        restorePass = ""
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }
    val activity = LocalActivity.current as? FragmentActivity
    val authTitle = stringResource(R.string.backup_auth_title)
    val working = ui == BackupUi.Working
    val passOk = pass.length >= BackupService.MIN_PASSPHRASE && pass == pass2

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        Status(ui)
        SectionCard(stringResource(R.string.backup_create_title)) {
            Text(stringResource(R.string.backup_create_body), style = MaterialTheme.typography.bodyMedium)
            PassField(pass, { pass = it }, stringResource(R.string.backup_passphrase))
            PassField(pass2, { pass2 = it }, stringResource(R.string.backup_passphrase_confirm))
            if (pass.isNotEmpty() && pass.length < BackupService.MIN_PASSPHRASE) {
                Text(stringResource(R.string.backup_passphrase_short), color = MaterialTheme.colorScheme.error)
            } else if (pass2.isNotEmpty() && pass != pass2) {
                Text(stringResource(R.string.backup_passphrase_mismatch), color = MaterialTheme.colorScheme.error)
            }
            Button(
                enabled = passOk && !working,
                onClick = { exportLauncher.launch("finanzas-" + LedgerTime.nowLocal().toLocalDate() + ".fzbk") },
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
            ) { Text(stringResource(R.string.backup_choose_file)) }
        }
        SectionCard(stringResource(R.string.restore_title)) {
            Text(stringResource(R.string.restore_body), style = MaterialTheme.typography.bodyMedium)
            PassField(restorePass, { restorePass = it }, stringResource(R.string.backup_passphrase))
            OutlinedButton(
                enabled = restorePass.isNotEmpty() && !working && activity != null,
                onClick = {
                    activity?.let { a ->
                        DeviceSecurity.authenticate(a, authTitle) { ok ->
                            if (ok) restoreLauncher.launch(arrayOf("*/*"))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
            ) { Text(stringResource(R.string.restore_choose_file)) }
            (ui as? BackupUi.Preview)?.let { preview ->
                PreviewText(preview.summary)
                Button(
                    onClick = { confirmReplace = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
                ) { Text(stringResource(R.string.restore_replace)) }
            }
        }
        SectionCard(stringResource(R.string.csv_title)) {
            WarningBanner(stringResource(R.string.csv_body))
            OutlinedButton(
                enabled = !working,
                onClick = { csvLauncher.launch("finanzas-" + LedgerTime.nowLocal().toLocalDate() + ".csv") },
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
            ) { Text(stringResource(R.string.csv_export)) }
        }
    }

    val preview = ui as? BackupUi.Preview
    if (confirmReplace && preview != null) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = { Text(stringResource(R.string.restore_confirm_body, preview.summary.transactions)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReplace = false
                        vm.applyRestore()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text(stringResource(R.string.restore_replace)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplace = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun PassField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(BackupService.MAX_PASSPHRASE)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PreviewText(s: BackupSummary) {
    val dash = stringResource(R.string.backup_dash)
    val first = s.firstMovement?.let { LedgerTime.display(LedgerTime.fromStorage(it)) } ?: dash
    val last = s.lastMovement?.let { LedgerTime.display(LedgerTime.fromStorage(it)) } ?: dash
    Text(stringResource(R.string.restore_preview, s.accounts, s.transactions, s.evidence, first, last))
}

/** Success text only after a verified result (docs/11 Success state). */
@Composable
private fun Status(ui: BackupUi) {
    val success = LocalSemanticColors.current.success
    when (ui) {
        BackupUi.Idle, is BackupUi.Preview -> Unit
        BackupUi.Working -> {
            CircularProgressIndicator()
            Text(stringResource(R.string.backup_working))
        }
        is BackupUi.Exported -> Text(
            stringResource(R.string.backup_done, ui.summary.accounts, ui.summary.transactions),
            color = success
        )
        is BackupUi.Restored -> Text(stringResource(R.string.restore_done, ui.summary.transactions), color = success)
        is BackupUi.CsvDone -> Text(stringResource(R.string.csv_done, ui.rows), color = success)
        is BackupUi.Error -> WarningBanner(stringResource(R.string.backup_error, ui.code))
    }
}
