package app.finanzas.domain

import java.time.Duration
import java.time.LocalDateTime

data class TransferCandidate(
    val id: String,
    val accountId: String,
    val outgoing: Boolean,
    val amountMinor: Long,
    val time: LocalDateTime
)
data class TransferPair(val outId: String, val inId: String)
data class ProposalResult(val pairs: List<TransferPair>, val ambiguousIds: Set<String>)

/** Mutual uniqueness is required: an incoming leg also needs exactly one outgoing candidate. */
object TransferProposals {
    const val WINDOW_MINUTES = 30L

    fun find(
        candidates: List<TransferCandidate>,
        rejected: Set<TransferPair>,
        windowMinutes: Long = WINDOW_MINUTES
    ): ProposalResult {
        require(windowMinutes >= 0)
        val edges = candidates.filter { it.outgoing }.flatMap { out ->
            candidates.filter { !it.outgoing }.filter { inn ->
                out.accountId != inn.accountId &&
                    out.amountMinor == inn.amountMinor &&
                    out.amountMinor > 0 &&
                    Duration.between(out.time, inn.time).abs() <= Duration.ofMinutes(windowMinutes) &&
                    TransferPair(out.id, inn.id) !in rejected
            }.map { TransferPair(out.id, it.id) }
        }
        val outCounts = edges.groupingBy { it.outId }.eachCount()
        val inCounts = edges.groupingBy { it.inId }.eachCount()
        val unique = edges.filter { outCounts[it.outId] == 1 && inCounts[it.inId] == 1 }
        val ambiguous = (edges - unique.toSet()).flatMap { listOf(it.outId, it.inId) }.toSet()
        return ProposalResult(unique, ambiguous)
    }
}
