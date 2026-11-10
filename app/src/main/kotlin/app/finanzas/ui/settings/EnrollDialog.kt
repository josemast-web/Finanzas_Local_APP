package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.finanzas.R
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.EnrolledSource
import app.finanzas.capture.SupportedBanks
import app.finanzas.data.EnrollResult
import app.finanzas.parser.AmountFormat
import app.finanzas.ui.theme.LocalSpacing

/** Enrollment form. Validation happens in SourceRepository; this dialog only shows the result. */
@Composable
fun EnrollDialog(
    initial: EnrollDraft,
    existing: EnrolledSource? = null,
    result: EnrollResult?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onSubmit: (CaptureRoute, String, String, String?, AmountFormat?) -> Unit
) {
    val spacing = LocalSpacing.current
    var route by remember(initial) { mutableStateOf(initial.route) }
    var key by remember(initial) { mutableStateOf(initial.key) }
    var label by remember(initial, existing) { mutableStateOf(existing?.label.orEmpty()) }
    var bank by remember(initial, existing) {
        mutableStateOf(existing?.bankId ?: SupportedBanks.BANCOLOMBIA.takeIf { initial.route == CaptureRoute.SMS })
    }
    var format by remember(initial, existing) { mutableStateOf(existing?.amountFormat) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (existing == null) R.string.sources_dialog_title else R.string.sources_edit_title))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.s)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                    CaptureRoute.entries.forEach { option ->
                        FilterChip(
                            selected = route == option,
                            enabled = existing == null,
                            onClick = {
                                route = option
                                onEdit()
                            },
                            label = { Text(routeName(option)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = key,
                    onValueChange = {
                        key = it
                        onEdit()
                    },
                    label = { Text(stringResource(keyLabel(route))) },
                    singleLine = true,
                    enabled = existing == null,
                    isError = result == EnrollResult.INVALID_KEY || result == EnrollResult.DUPLICATE,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = {
                        label = it
                        onEdit()
                    },
                    label = { Text(stringResource(R.string.sources_field_label)) },
                    singleLine = true,
                    isError = result == EnrollResult.INVALID_LABEL,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.sources_bank), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                    FilterChip(
                        selected = bank == SupportedBanks.BANCOLOMBIA,
                        onClick = {
                            bank = SupportedBanks.BANCOLOMBIA
                            format = null
                            onEdit()
                        },
                        label = { Text(stringResource(R.string.account_bank_bancolombia)) }
                    )
                    FilterChip(
                        selected = bank == null,
                        onClick = {
                            bank = null
                            format = null
                            onEdit()
                        },
                        label = { Text(stringResource(R.string.account_bank_other)) }
                    )
                }
                if (route == CaptureRoute.NOTIFICATION) {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                        FilterChip(
                            selected = bank == SupportedBanks.NEQUI,
                            onClick = {
                                bank = SupportedBanks.NEQUI
                                format = AmountFormat.CO
                                onEdit()
                            },
                            label = { Text(stringResource(R.string.account_bank_nequi)) }
                        )
                        FilterChip(
                            selected = bank == SupportedBanks.NU,
                            onClick = {
                                bank = SupportedBanks.NU
                                format = AmountFormat.CO
                                onEdit()
                            },
                            label = { Text(stringResource(R.string.account_bank_nu)) }
                        )
                    }
                }
                if (bank != null) {
                    Text(stringResource(R.string.sources_format), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                        FilterChip(
                            selected = format == AmountFormat.CO,
                            onClick = {
                                format = AmountFormat.CO
                                onEdit()
                            },
                            label = { Text(stringResource(R.string.sources_format_co)) }
                        )
                        FilterChip(
                            selected = format == AmountFormat.US,
                            enabled = bank == SupportedBanks.BANCOLOMBIA,
                            onClick = {
                                format = AmountFormat.US
                                onEdit()
                            },
                            label = { Text(stringResource(R.string.sources_format_us)) }
                        )
                    }
                    Text(stringResource(R.string.sources_format_help), style = MaterialTheme.typography.bodySmall)
                }
                errorText(result, route)?.let { message ->
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSubmit(route, key, label, bank, format.takeIf { bank != null })
            }) { Text(stringResource(if (existing == null) R.string.sources_save else R.string.sources_edit_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

private fun keyLabel(route: CaptureRoute): Int = when (route) {
    CaptureRoute.SMS -> R.string.sources_field_key_sms
    CaptureRoute.NOTIFICATION -> R.string.sources_field_key_package
}

@Composable
private fun errorText(result: EnrollResult?, route: CaptureRoute): String? = when (result) {
    EnrollResult.INVALID_KEY -> stringResource(
        if (route == CaptureRoute.SMS) R.string.sources_error_key_sms else R.string.sources_error_key_package
    )
    EnrollResult.INVALID_LABEL -> stringResource(R.string.sources_error_label)
    EnrollResult.INVALID_BANK -> stringResource(R.string.sources_error_bank)
    EnrollResult.DUPLICATE -> stringResource(R.string.sources_error_duplicate)
    EnrollResult.WRITE_FAILED -> stringResource(R.string.sources_error_write)
    EnrollResult.ADDED, null -> null
}
