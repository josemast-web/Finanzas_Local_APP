package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.EnrolledSource
import app.finanzas.capture.SupportedBanks
import app.finanzas.data.EnrollResult
import app.finanzas.data.SourcesState
import app.finanzas.parser.AmountFormat
import app.finanzas.ui.SmsHistoryUiState
import app.finanzas.ui.components.RowGroup
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun routeName(route: CaptureRoute): String = when (route) {
    CaptureRoute.SMS -> stringResource(R.string.sources_route_sms)
    CaptureRoute.NOTIFICATION -> stringResource(R.string.sources_route_notification)
}

/** F03: sources come from observed events or owner input, never from a shipped list. */
@Composable
fun SourcesScreen(
    sources: SourcesState,
    enrollResult: EnrollResult?,
    onEnroll: (CaptureRoute, String, String, String?, AmountFormat?) -> Unit,
    onClearResult: () -> Unit,
    onRemove: (EnrolledSource) -> Unit,
    onUpdate: (EnrolledSource, String, String?, AmountFormat?) -> Unit,
    onSetDiscovery: (Boolean) -> Unit,
    history: SmsHistoryUiState,
    onDiscoverSms: () -> Unit
) {
    val spacing = LocalSpacing.current
    var draft by remember { mutableStateOf<EnrollDraft?>(null) }
    var pendingRemoval by remember { mutableStateOf<EnrolledSource?>(null) }
    var editing by remember { mutableStateOf<EnrolledSource?>(null) }

    LaunchedEffect(enrollResult) {
        if (enrollResult == EnrollResult.ADDED) {
            draft = null
            editing = null
            onClearResult()
        }
    }

    run {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(spacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            if (sources.enrolled.isEmpty()) {
                Text(
                    stringResource(R.string.sources_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RowGroup(sources.enrolled) { source ->
                EnrolledRow(source = source, onEdit = { editing = source }, onRemove = { pendingRemoval = source })
            }
            Button(
                onClick = { draft = EnrollDraft(CaptureRoute.SMS, "") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.xxxl)
            ) { Text(stringResource(R.string.sources_add)) }
            Card(Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.sources_discovery_title)) },
                    supportingContent = { Text(stringResource(R.string.sources_discovery_body)) },
                    trailingContent = { Switch(checked = sources.discoveryEnabled, onCheckedChange = onSetDiscovery) }
                )
            }
            if (sources.discoveryEnabled) {
                Candidates(sources = sources, onPick = { route, key -> draft = EnrollDraft(route, key) })
            }
            Button(
                onClick = onDiscoverSms,
                enabled = !history.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
            ) { Text(stringResource(R.string.sources_scan_inbox)) }
            history.errorCode?.let { Text(historyErrorText(it)) }
            RowGroup(history.candidates) { candidate ->
                ListItem(
                    headlineContent = { Text(candidate.key) },
                    supportingContent = { Text(stringResource(R.string.sources_inbox_count, candidate.count)) },
                    trailingContent = {
                        TextButton(onClick = { draft = EnrollDraft(CaptureRoute.SMS, candidate.key) }) {
                            Text(stringResource(R.string.sources_enroll))
                        }
                    }
                )
            }
        }
    }

    draft?.let { current ->
        EnrollDialog(
            initial = current,
            result = enrollResult,
            onDismiss = {
                draft = null
                onClearResult()
            },
            onEdit = onClearResult,
            onSubmit = onEnroll
        )
    }
    editing?.let { source ->
        EnrollDialog(
            initial = EnrollDraft(source.route, source.key),
            existing = source,
            result = enrollResult,
            onDismiss = {
                editing = null
                onClearResult()
            },
            onEdit = onClearResult,
            onSubmit = { _, _, label, bank, format -> onUpdate(source, label, bank, format) }
        )
    }
    pendingRemoval?.let { source ->
        RemoveDialog(
            source = source,
            onDismiss = { pendingRemoval = null },
            onConfirm = {
                onRemove(source)
                pendingRemoval = null
            }
        )
    }
}

@Composable
private fun EnrolledRow(source: EnrolledSource, onEdit: () -> Unit, onRemove: () -> Unit) {
    ListItem(
        headlineContent = { Text(source.label) },
        supportingContent = {
            val format = when (source.amountFormat) {
                AmountFormat.CO -> stringResource(R.string.sources_format_co)
                AmountFormat.US -> stringResource(R.string.sources_format_us)
                AmountFormat.AUTO_STRICT, null -> stringResource(R.string.none)
            }
            if (source.bankId != null) {
                val bank = when (source.bankId) {
                    SupportedBanks.BANCOLOMBIA -> stringResource(R.string.account_bank_bancolombia)
                    SupportedBanks.NEQUI -> stringResource(R.string.account_bank_nequi)
                    SupportedBanks.NU -> stringResource(R.string.account_bank_nu)
                    else -> stringResource(R.string.account_bank_other)
                }
                Text("${routeName(source.route)} · ${source.key} · $bank · $format")
            } else {
                Text(stringResource(R.string.sources_item_caption, routeName(source.route), source.key))
            }
        },
        trailingContent = {
            androidx.compose.foundation.layout.Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.sources_edit_title))
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.cd_remove_source, source.label)
                    )
                }
            }
        }
    )
}

@Composable
private fun Candidates(sources: SourcesState, onPick: (CaptureRoute, String) -> Unit) {
    SectionHeader(stringResource(R.string.sources_candidates_title))
    val candidates = sources.smsCandidates.map { CaptureRoute.SMS to it } +
        sources.notificationCandidates.map { CaptureRoute.NOTIFICATION to it }
    if (candidates.isEmpty() && sources.hiddenSmsCandidates == 0) {
        Text(
            stringResource(R.string.sources_candidates_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    RowGroup(candidates) { (route, key) ->
        ListItem(
            headlineContent = { Text(key) },
            supportingContent = { Text(routeName(route)) },
            trailingContent = {
                TextButton(onClick = { onPick(route, key) }) { Text(stringResource(R.string.sources_enroll)) }
            }
        )
    }
    if (sources.hiddenSmsCandidates > 0) {
        Text(
            stringResource(R.string.sources_hidden_long_numbers, sources.hiddenSmsCandidates),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RemoveDialog(source: EnrolledSource, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sources_remove_title)) },
        text = { Text(stringResource(R.string.sources_remove_body, source.label)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text(stringResource(R.string.sources_remove_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
