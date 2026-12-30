package app.finanzas.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.theme.LocalSpacing
import java.time.Duration

/** A proposed pair: both legs, why they match, and one primary answer. */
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
    val spacing = LocalSpacing.current
    val legs = listOfNotNull(out, inn)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.m), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            legs.forEach { row -> TransactionRowItem(row) { onOpen(row.tx.id) } }
            if (legs.size == 2) {
                val (first, second) = legs.map { LedgerTime.fromStorage(it.tx.occurredAt) }
                Text(
                    stringResource(R.string.transfer_difference, Duration.between(first, second).abs().toMinutes()),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            val full = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
            Button(onClick = { onDecide(group.id, true) }, enabled = !busy, modifier = full) {
                Text(stringResource(R.string.transfer_confirm))
            }
            OutlinedButton(onClick = { onDecide(group.id, false) }, enabled = !busy, modifier = full) {
                Text(stringResource(R.string.transfer_reject))
            }
        }
    }
}
