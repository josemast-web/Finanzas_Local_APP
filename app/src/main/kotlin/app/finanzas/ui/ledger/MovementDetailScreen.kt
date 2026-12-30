package app.finanzas.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.TransferPairing
import app.finanzas.ui.components.AmountText
import app.finanzas.ui.components.InfoRow
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.PayeeBadge
import app.finanzas.ui.components.SectionCard
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.components.payeeTitle
import app.finanzas.ui.theme.LocalSpacing

/** Movement detail with review actions (docs/12 F06 step 2-3). */
@Composable
fun MovementDetailScreen(
    row: TransactionRow?,
    evidence: List<RawMessageEntity>,
    onEdit: (confirm: Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDiscard: (delete: Boolean) -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
    classification: @Composable () -> Unit = {}
) {
    val spacing = LocalSpacing.current
    if (row == null) {
        LoadingContent(modifier)
        return
    }
    val tx = row.tx
    var discard by remember { mutableStateOf<Boolean?>(null) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        SectionCard {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PayeeBadge(tx.merchant, tx.type)
                Column {
                    Text(
                        payeeTitle(tx) ?: stringResource(Labels.type(tx.type)),
                        style = MaterialTheme.typography.titleMedium
                    )
                    AmountText(
                        tx.type,
                        tx.amountMinor,
                        tx.status == LedgerStatus.PENDING,
                        MaterialTheme.typography.headlineMedium
                    )
                }
            }
        }
        tx.pendingReason?.let { WarningBanner(stringResource(Labels.reason(it))) }
        SectionCard(gap = spacing.xs) {
            InfoRow(stringResource(R.string.field_type), stringResource(Labels.type(tx.type)))
            InfoRow(stringResource(R.string.field_status), stringResource(Labels.status(tx.status)))
            InfoRow(stringResource(R.string.field_account), row.accountLabel ?: stringResource(R.string.no_account))
            InfoRow(stringResource(R.string.field_category), row.categoryName ?: stringResource(R.string.no_category))
            InfoRow(stringResource(R.string.field_date), LedgerTime.display(LedgerTime.fromStorage(tx.occurredAt)))
            if (tx.merchant != null || tx.type != app.finanzas.parser.TxType.EXPENSE) {
                tx.counterpartyLast4?.let { InfoRow(stringResource(R.string.field_counterparty), "*$it") }
            }
            tx.note?.takeIf { it.isNotBlank() }?.let { InfoRow(stringResource(R.string.field_note), it) }
            InfoRow(
                stringResource(R.string.field_origin),
                stringResource(
                    when (tx.origin) {
                        Origin.MANUAL -> R.string.origin_manual
                        Origin.CAPTURED -> R.string.origin_captured
                        Origin.IMPORTED -> R.string.origin_imported
                    }
                )
            )
        }
        if (tx.status == LedgerStatus.PENDING || tx.status == LedgerStatus.CONFIRMED) {
            SectionCard { classification() }
        }
        if (tx.origin != Origin.MANUAL) EvidenceCard(evidence)
        Actions(
            tx.status,
            tx.transferGroupId != null,
            tx.accountId == null,
            TransferPairing.requiresPair(tx.type, tx.transferGroupId) || tx.transferGroupId != null,
            onEdit,
            onConfirm,
            onRestore
        ) { discard = it }
    }
    discard?.let { delete ->
        DiscardDialog(delete, onDismiss = { discard = null }) {
            discard = null
            onDiscard(delete)
        }
    }
}

@Composable
private fun EvidenceCard(evidence: List<RawMessageEntity>) {
    SectionHeader(stringResource(R.string.evidence_title))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LocalSpacing.current.l)) {
            val bodies = evidence.mapNotNull { it.sanitizedBody }
            if (bodies.isEmpty()) {
                Text(stringResource(R.string.evidence_unavailable), style = MaterialTheme.typography.bodyMedium)
            } else {
                bodies.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun Actions(
    status: LedgerStatus,
    isTransferLeg: Boolean,
    accountMissing: Boolean,
    transferNeedsPair: Boolean,
    onEdit: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onRestore: () -> Unit,
    onDiscard: (Boolean) -> Unit
) {
    val spacing = LocalSpacing.current
    val full = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
    if (status == LedgerStatus.PENDING) {
        if (transferNeedsPair) {
            Text(stringResource(R.string.confirm_needs_transfer_pair), style = MaterialTheme.typography.bodyMedium)
        } else if (accountMissing) {
            Text(stringResource(R.string.confirm_needs_account), style = MaterialTheme.typography.bodyMedium)
        } else {
            Button(onClick = onConfirm, modifier = full) { Text(stringResource(R.string.confirm)) }
        }
        if (!isTransferLeg) {
            OutlinedButton(onClick = {
                onEdit(true)
            }, modifier = full) { Text(stringResource(R.string.edit_and_confirm)) }
        }
        OutlinedButton(onClick = { onDiscard(false) }, modifier = full) { Text(stringResource(R.string.ignore)) }
    } else if (status == LedgerStatus.CONFIRMED) {
        if (isTransferLeg) {
            Text(stringResource(R.string.error_transfer_leg), style = MaterialTheme.typography.bodySmall)
        } else {
            OutlinedButton(onClick = { onEdit(false) }, modifier = full) { Text(stringResource(R.string.edit)) }
        }
        OutlinedButton(onClick = { onDiscard(true) }, modifier = full) { Text(stringResource(R.string.delete)) }
    } else if (status == LedgerStatus.IGNORED) {
        Button(onClick = onRestore, modifier = full) { Text(stringResource(R.string.ignored_restore)) }
    }
}

@Composable
private fun DiscardDialog(delete: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (delete) R.string.discard_delete_title else R.string.discard_ignore_title)) },
        text = { Text(stringResource(if (delete) R.string.discard_delete_body else R.string.discard_ignore_body)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text(stringResource(if (delete) R.string.delete else R.string.ignore)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
