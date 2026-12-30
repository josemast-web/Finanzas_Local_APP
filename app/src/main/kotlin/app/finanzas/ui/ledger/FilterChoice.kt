package app.finanzas.ui.ledger

import app.finanzas.data.db.LedgerStatus
import app.finanzas.parser.TxType

/** Saved filter choices: IDs and enum names only. */
data class FilterChoice(
    val allMonths: Boolean = false,
    val accountId: String? = null,
    val type: TxType? = null,
    val status: LedgerStatus? = null,
    val tagId: String? = null,
    val excludedOnly: Boolean = false
) {
    fun encode(): List<String> = listOf(
        allMonths.toString(),
        accountId.orEmpty(),
        type?.name.orEmpty(),
        status?.name.orEmpty(),
        tagId.orEmpty(),
        excludedOnly.toString()
    )

    companion object {
        fun decode(saved: List<String>): FilterChoice {
            val fields = saved.iterator()
            return FilterChoice(
                fields.next().toBoolean(),
                fields.next().ifEmpty { null },
                fields.next().let { name -> TxType.entries.firstOrNull { it.name == name } },
                fields.next().let { name -> LedgerStatus.entries.firstOrNull { it.name == name } },
                fields.next().ifEmpty { null },
                fields.next().toBoolean()
            )
        }
    }
}
