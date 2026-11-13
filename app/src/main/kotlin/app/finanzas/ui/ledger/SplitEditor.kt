package app.finanzas.ui.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.domain.Money
import app.finanzas.domain.SplitPolicy
import app.finanzas.parser.ManualAmount
import app.finanzas.ui.components.ChoiceDialog
import java.util.UUID

private data class SplitDraft(
    val id: String,
    val amount: String = "",
    val categoryId: String? = null,
    val note: String = ""
)

@Composable
fun SplitEditor(
    tx: TransactionEntity,
    existing: List<TransactionSplitEntity>,
    categories: List<CategoryEntity>,
    onSave: (List<TransactionSplitEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    var lines by remember {
        mutableStateOf(
            existing.sortedBy {
                it.sortOrder
            }.map { SplitDraft(it.id, Money.editable(it.amountMinor), it.categoryId, it.note.orEmpty()) }
        )
    }
    var picking by remember { mutableStateOf<Int?>(null) }
    val parsed = lines.mapIndexed { index, line ->
        TransactionSplitEntity(
            line.id,
            tx.id,
            line.categoryId,
            ManualAmount.toMinorUnits(line.amount) ?: 0L,
            line.note.trim().ifEmpty { null },
            index
        )
    }
    val valid = SplitPolicy.validate(tx, parsed) == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.split_edit)) },
        text = {
            Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.split_total, Money.format(tx.amountMinor)))
                lines.forEachIndexed { index, line ->
                    OutlinedTextField(value = line.amount, onValueChange = { value ->
                        lines =
                            lines.toMutableList().also { it[index] = line.copy(amount = value.take(24)) }
                    }, label = { Text(stringResource(R.string.field_amount)) })
                    TextButton(onClick = { picking = index }) {
                        Text(
                            categories.firstOrNull { it.id == line.categoryId }?.name
                                ?: stringResource(R.string.no_category)
                        )
                    }
                    OutlinedTextField(value = line.note, onValueChange = { value ->
                        lines =
                            lines.toMutableList().also {
                                it[index] =
                                    line.copy(note = value.filterNot(Char::isISOControl).take(200))
                            }
                    }, label = { Text(stringResource(R.string.field_note)) })
                    TextButton(onClick = {
                        lines = lines.filterIndexed { i, _ -> i != index }
                    }) { Text(stringResource(R.string.delete)) }
                }
                TextButton(onClick = {
                    lines = lines + SplitDraft(UUID.randomUUID().toString())
                }) { Text(stringResource(R.string.split_add)) }
                if (!valid) Text(stringResource(R.string.split_invalid))
                TextButton(onClick = { lines = emptyList() }) { Text(stringResource(R.string.split_clear)) }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(parsed) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
    picking?.let { index ->
        ChoiceDialog(
            stringResource(R.string.field_category),
            listOf<CategoryEntity?>(null) + categories.filter { !it.archived },
            {
                it?.name
                    ?: stringResource(R.string.no_category)
            },
            { category ->
                lines = lines.toMutableList().also { it[index] = it[index].copy(categoryId = category?.id) }
                picking = null
            }
        ) { picking = null }
    }
}
