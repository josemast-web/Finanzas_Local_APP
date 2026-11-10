package app.finanzas.domain

import app.finanzas.parser.TxType

/** An explicit owner-selected counter-account is required for an own transfer. */
data class TransferPairPlan(val outAccountId: String, val inAccountId: String, val existingIsOut: Boolean)

object TransferPairing {
    fun requiresPair(type: TxType, groupId: String?): Boolean =
        (type == TxType.TRANSFER_OUT || type == TxType.TRANSFER_IN) && groupId == null

    fun plan(type: TxType, accountId: String, counterAccountId: String?): TransferPairPlan? {
        if (counterAccountId == null || counterAccountId == accountId) return null
        return when (type) {
            TxType.TRANSFER_OUT -> TransferPairPlan(accountId, counterAccountId, true)
            TxType.TRANSFER_IN -> TransferPairPlan(counterAccountId, accountId, false)
            else -> null
        }
    }
}
