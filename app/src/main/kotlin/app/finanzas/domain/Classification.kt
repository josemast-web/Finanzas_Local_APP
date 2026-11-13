package app.finanzas.domain

import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.parser.TxType

/** Stable keys map to the fixed chart palette and material-icons-core only. */
object CategoryStyle {
    val colors = listOf("blue", "purple", "teal", "orange", "gray")
    val icons = listOf("ShoppingCart", "Home", "Favorite", "Star", "Build")

    fun valid(category: CategoryEntity, all: List<CategoryEntity>): Boolean {
        if (category.colorKey !in colors || category.iconKey !in icons) return false
        val children = all.filter { it.parentId == category.id }
        if (children.any { it.kind != category.kind }) return false
        val parentId = category.parentId ?: return true
        return all.singleOrNull { it.id == parentId }?.let { parent ->
            parent.id != category.id &&
                parent.parentId == null &&
                (category.archived || !parent.archived) &&
                parent.kind == category.kind &&
                all.none { it.parentId == category.id }
        } ?: false
    }
}

object SplitPolicy {
    private const val MAX_NOTE = 200
    fun validate(parent: TransactionEntity, lines: List<TransactionSplitEntity>): String? {
        if (lines.isEmpty()) return null
        if (parent.transferGroupId != null || parent.type in setOf(TxType.TRANSFER_IN, TxType.TRANSFER_OUT)) {
            return "SPLIT_TRANSFER"
        }
        if (lines.any { it.transactionId != parent.id || it.amountMinor <= 0 || (it.note?.length ?: 0) > MAX_NOTE }) {
            return "SPLIT_LINE"
        }
        if (lines.map { it.id }.distinct().size != lines.size ||
            lines.map { it.sortOrder }.sorted() != lines.indices.toList()
        ) {
            return "SPLIT_ORDER"
        }
        val sum = try {
            lines.fold(0L) { total, line -> Math.addExact(total, line.amountMinor) }
        } catch (_: ArithmeticException) {
            return "SPLIT_OVERFLOW"
        }
        return "SPLIT_SUM".takeIf { sum != parent.amountMinor }
    }
}

/** Reporting projection leaves the balance ledger untouched. */
fun reportLines(tx: TransactionEntity, splits: List<TransactionSplitEntity>): List<TransactionEntity> {
    if (tx.excludeFromReports) return emptyList()
    if (tx.status != app.finanzas.data.db.LedgerStatus.CONFIRMED) return listOf(tx)
    val lines = splits.filter { it.transactionId == tx.id }.sortedBy { it.sortOrder }
    return if (lines.isEmpty()) {
        listOf(tx)
    } else {
        lines.map {
            tx.copy(categoryId = it.categoryId, amountMinor = it.amountMinor, note = it.note)
        }
    }
}

object TagPolicy {
    private const val MAX_NAME = 30

    fun validName(name: String): Boolean {
        val lengthAndTrim = name.isNotBlank() && name.length <= MAX_NAME && name == name.trim()
        val characters = name.none(Char::isISOControl) && '|' !in name
        return lengthAndTrim && characters
    }
}
