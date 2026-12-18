package app.finanzas.data

import app.finanzas.data.db.Origin
import app.finanzas.data.db.TransactionEntity
import app.finanzas.domain.CaptureDecision
import app.finanzas.domain.EmailMovement
import app.finanzas.domain.LedgerTime
import app.finanzas.parser.TxType
import java.time.Duration
import java.time.LocalDateTime

/** Cross-source signals defer review. A match never updates or merges an existing movement. */
internal class EmailMatching(transactions: List<TransactionEntity>) {
    private data class Key(val debit: Boolean, val amount: Long)

    private data class Candidate(val time: LocalDateTime, val account: String?, val manual: Boolean)

    private val byAmount = buildMap<Key, MutableList<Candidate>> {
        for (tx in transactions) {
            add(tx.type, tx.amountMinor, tx.occurredAt, tx)
            add(tx.derivedType, tx.derivedAmountMinor, tx.derivedOccurredAt, tx)
        }
    }

    fun possible(row: EmailMovement, account: String?, bankIds: Set<String>): Boolean {
        val key = Key(direction(row.type) == true, row.amountMinor)
        val time = row.time.occurredAt
        return byAmount[key].orEmpty().any { candidate ->
            val compatible = candidate.account == null ||
                if (account == null) candidate.account in bankIds else candidate.account == account
            compatible && close(time, row.time.dayOnly, candidate)
        }
    }

    private fun close(time: LocalDateTime, dayOnly: Boolean, candidate: Candidate): Boolean {
        if (dayOnly || candidate.manual) return time.toLocalDate() == candidate.time.toLocalDate()
        val difference = Duration.between(time, candidate.time).abs()
        return difference <= Duration.ofMinutes(CaptureDecision.SIMILAR_WINDOW_MINUTES)
    }

    private fun MutableMap<Key, MutableList<Candidate>>.add(
        type: TxType?,
        amount: Long?,
        time: String?,
        tx: TransactionEntity
    ) {
        val debit = direction(type) ?: return
        if (amount == null || time == null) return
        val candidate = Candidate(LedgerTime.fromStorage(time), tx.accountId, tx.origin == Origin.MANUAL)
        getOrPut(Key(debit, amount), ::mutableListOf).add(candidate)
    }

    private fun direction(type: TxType?): Boolean? = when (type) {
        TxType.EXPENSE, TxType.TRANSFER_OUT -> true
        TxType.INCOME, TxType.TRANSFER_IN, TxType.REFUND -> false
        TxType.ADJUSTMENT, null -> null
    }
}
