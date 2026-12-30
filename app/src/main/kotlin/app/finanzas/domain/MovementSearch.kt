package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TransactionRow
import app.finanzas.parser.TxType
import java.text.Normalizer
import java.util.Locale

/** Filters of the Movements list. Null or false means "any". */
data class MovementFilter(
    val query: String = "",
    val categoryIds: Set<String?>? = null,
    val accountId: String? = null,
    val type: TxType? = null,
    val status: LedgerStatus? = null,
    val excludedOnly: Boolean = false,
    val taggedIds: Set<String>? = null
) {
    val narrowed: Boolean get() = this != MovementFilter()
}

object MovementSearch {
    private val marks = Regex("\\p{Mn}+")

    /** Case and accents never matter: "cafe" finds "Café". */
    fun fold(text: String): String =
        marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT).trim()

    fun apply(rows: List<TransactionRow>, filter: MovementFilter): List<TransactionRow> {
        val needle = fold(filter.query)
        return rows.filter { row -> matches(row, filter) && (needle.isEmpty() || contains(row, needle)) }
    }

    private fun matches(row: TransactionRow, f: MovementFilter): Boolean {
        val tx = row.tx
        val categoryOk = f.categoryIds == null || tx.categoryId in f.categoryIds
        val accountOk = f.accountId == null || tx.accountId == f.accountId
        val typeOk = f.type == null || tx.type == f.type
        val statusOk = f.status == null || tx.status == f.status
        val tagOk = f.taggedIds == null || tx.id in f.taggedIds
        return categoryOk && accountOk && typeOk && statusOk && tagOk && (!f.excludedOnly || tx.excludeFromReports)
    }

    private fun contains(row: TransactionRow, needle: String): Boolean {
        val amount = Money.format(row.tx.amountMinor)
        return listOfNotNull(
            row.categoryName,
            row.accountLabel,
            row.tx.note,
            row.tx.merchant,
            row.tx.counterpartyLast4,
            amount,
            // Lets the owner type 12000 for "$ 12.000".
            amount.replace(".", "")
        ).any { needle in fold(it) }
    }
}
