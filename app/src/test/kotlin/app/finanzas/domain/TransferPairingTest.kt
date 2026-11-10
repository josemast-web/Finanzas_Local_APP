package app.finanzas.domain

import app.finanzas.parser.TxType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// TRF-01/TRF-02: own-transfer legs need an explicit, distinct counter-account.
class TransferPairingTest {
    @Test
    fun outgoingAndIncomingPlansKeepTheCorrectDirection() {
        assertEquals(
            TransferPairPlan("savings", "cash", true),
            TransferPairing.plan(TxType.TRANSFER_OUT, "savings", "cash")
        )
        assertEquals(
            TransferPairPlan("savings", "cash", false),
            TransferPairing.plan(TxType.TRANSFER_IN, "cash", "savings")
        )
    }

    @Test
    fun missingSameAccountAndNonTransferCannotBecomePairs() {
        assertNull(TransferPairing.plan(TxType.TRANSFER_OUT, "savings", null))
        assertNull(TransferPairing.plan(TxType.TRANSFER_OUT, "savings", "savings"))
        assertNull(TransferPairing.plan(TxType.EXPENSE, "savings", "cash"))
    }

    @Test
    fun aTransferWithoutAGroupNeedsClassification() {
        assertTrue(TransferPairing.requiresPair(TxType.TRANSFER_OUT, null))
        assertTrue(TransferPairing.requiresPair(TxType.TRANSFER_IN, null))
        assertFalse(TransferPairing.requiresPair(TxType.TRANSFER_OUT, "group"))
        assertFalse(TransferPairing.requiresPair(TxType.EXPENSE, null))
    }
}
