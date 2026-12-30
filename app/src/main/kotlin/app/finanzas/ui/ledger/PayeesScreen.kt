package app.finanzas.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.Money
import app.finanzas.domain.PayeeGroup
import app.finanzas.domain.payeeGroups
import app.finanzas.ui.components.GroupedRow
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.LocalBottomBarSpace
import app.finanzas.ui.components.PayeeBadge
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun PayeesScreen(rows: List<TransactionRow>?, onOpen: (String) -> Unit) {
    if (rows == null) {
        LoadingContent()
        return
    }
    val groups = remember(rows) { payeeGroups(rows) }
    val named = rows.count { it.tx.merchant != null }
    val spacing = LocalSpacing.current
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        contentPadding = PaddingValues(top = spacing.m, bottom = LocalBottomBarSpace.current + spacing.l)
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                    Text(stringResource(R.string.payee_period), style = MaterialTheme.typography.titleMedium)
                    if (rows.isEmpty()) {
                        Text(stringResource(R.string.payee_empty))
                    } else {
                        Text(stringResource(R.string.payee_counts, named, rows.size - named))
                        Text(stringResource(R.string.payee_info), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        groups.forEach { group ->
            val showing = expanded == group.id
            val count = if (showing) group.rows.size + 1 else 1
            item(key = "group-" + group.id) {
                GroupedRow(0, count, Modifier.padding(top = spacing.s)) {
                    PayeeHeader(group, showing) { expanded = if (showing) null else group.id }
                }
            }
            if (showing) {
                itemsIndexed(group.rows, key = { _, row -> row.tx.id }) { index, row ->
                    GroupedRow(index + 1, count) {
                        TransactionRowItem(row) { onOpen(row.tx.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PayeeHeader(group: PayeeGroup, expanded: Boolean, onToggle: () -> Unit) {
    val count = group.rows.size
    val action = if (expanded) R.string.payee_close else R.string.payee_open
    ListItem(
        modifier = Modifier.clickable(onClickLabel = stringResource(action), onClick = onToggle),
        leadingContent = { PayeeBadge(group.label) },
        headlineContent = {
            Text(group.label ?: stringResource(R.string.payee_missing), style = MaterialTheme.typography.titleSmall)
        },
        supportingContent = {
            Text(pluralStringResource(R.plurals.payee_payments, count, count) + " · " + stringResource(action))
        },
        trailingContent = {
            Text(
                group.total?.let(Money::format) ?: stringResource(R.string.value_unknown),
                style = MaterialTheme.typography.titleSmall
            )
        }
    )
}
