package app.finanzas.backup

import app.finanzas.data.db.LedgerStatus
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.parser.TxType

object CsvRows {
    fun from(
        snapshot: BackupSnapshot,
        typeLabel: (TxType) -> String,
        statusLabel: (LedgerStatus) -> String = { it.name }
    ): List<CsvExport.Row> {
        val accounts = snapshot.accounts.associate { it.id to it.label }
        val categories = snapshot.categories.associate { it.id to it.name }
        val tags = snapshot.tags.associate { it.id to it.name }
        val links = snapshot.transactionTags.groupBy { it.transactionId }
        val splits = snapshot.splits.groupBy { it.transactionId }
        return snapshot.transactions.filter { it.status in setOf(LedgerStatus.CONFIRMED, LedgerStatus.PENDING) }
            .sortedBy { it.occurredAt }.flatMap { tx ->
                val lines = splits[tx.id].orEmpty().sortedBy { it.sortOrder }
                val base = CsvExport.Row(
                    date = LedgerTime.display(LedgerTime.fromStorage(tx.occurredAt)), type = typeLabel(tx.type),
                    status = statusLabel(
                        tx.status
                    ),
                    account = accounts[tx.accountId].orEmpty(), category = categories[tx.categoryId].orEmpty(),
                    amount = Money.editable(tx.amountMinor).replace(".", ""), note = tx.note.orEmpty(),
                    merchant = tx.merchant.orEmpty(),
                    tags = links[tx.id].orEmpty().mapNotNull {
                        tags[it.tagId]
                    }.sorted().joinToString("|"),
                    excluded = tx.excludeFromReports
                )
                if (lines.isEmpty()) {
                    listOf(base)
                } else {
                    lines.mapIndexed { index, line ->
                        base.copy(
                            category = categories[line.categoryId].orEmpty(),
                            amount = Money.editable(line.amountMinor).replace(".", ""),
                            note = line.note.orEmpty(),
                            splitIndex =
                            index + 1
                        )
                    }
                }
            }
    }
}
