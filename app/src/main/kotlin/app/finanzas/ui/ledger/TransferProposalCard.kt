package app.finanzas.ui.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.ui.components.AmountText
import java.time.Duration

@Composable
fun TransferProposalCard(
    group: TransferGroupEntity,
    onOpen: (String) -> Unit,
    busy: Boolean,
    onDecide: (String, Boolean) -> Unit,
    vm: LedgerViewModel = viewModel(factory = LedgerViewModel.Factory)
) {
    val out by remember(group.id) { vm.row(group.outTransactionId) }.collectAsStateWithLifecycle(null)
    val inn by remember(group.id) { vm.row(group.inTransactionId) }.collectAsStateWithLifecycle(null)
    Card {
        Column {
            listOfNotNull(out, inn).forEach { row ->
                TextButton(onClick = {
                    onOpen(row.tx.id)
                }) { Text("${row.accountLabel.orEmpty()} - ${row.tx.occurredAt}") }
                AmountText(row.tx.type, row.tx.amountMinor, true)
            }
            if (out != null && inn != null) {
                val minutes = Duration.between(
                    LedgerTime.fromStorage(checkNotNull(out).tx.occurredAt),
                    LedgerTime.fromStorage(checkNotNull(inn).tx.occurredAt)
                ).abs().toMinutes()
                Text(stringResource(R.string.transfer_difference, minutes))
            }
            TextButton(onClick = {
                onDecide(group.id, true)
            }, enabled = !busy) { Text(stringResource(R.string.transfer_confirm)) }
            TextButton(onClick = {
                onDecide(group.id, false)
            }, enabled = !busy) { Text(stringResource(R.string.transfer_reject)) }
        }
    }
}
