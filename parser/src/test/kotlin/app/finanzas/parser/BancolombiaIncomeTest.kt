package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Owner-confirmed SMS rules (2026-11-09). Names, keys and phones are synthetic. */
class BancolombiaIncomeTest {
    private val parser = BancolombiaParser(AmountFormat.US)

    private fun parse(raw: String): ParseResult {
        val safe = MessageMasker.sanitize(raw) as SanitizationResult.Sanitized
        assertEquals(safe.copy(merchant = null), MessageMasker.sanitize(safe.body))
        return parser.parse(SanitizedMessage("bancolombia", CaptureSource.SMS, safe.body, 1_000L, 2_000L))
    }

    @Test
    fun receivedTransferIsIncomeAndDropsNamesAndKey() {
        val raw = "Bancolombia: NOMBRE, recibiste una transferencia de PERSONA DE PRUEBA por \$8,000.00 " +
            "en tu cuenta *1234 conectada a la llave 0000000000 el 26/09/26 a las 20:08. " +
            "Con llaves es de una y gratis. Dudas al 018000000000. "
        val safe = MessageMasker.sanitize(raw) as SanitizationResult.Sanitized
        assertEquals("Bancolombia: Recibiste \$8,000.00 en tu cuenta *1234 el 26/09/26 a las 20:08", safe.body)
        assertFalse(safe.body.contains("PRUEBA"))
        assertFalse(safe.body.contains("0000000000"))
        val tx = (parse(raw) as ParseResult.Success).transaction
        assertEquals(TxType.INCOME, tx.type)
        assertEquals(800_000L, tx.amountMinor)
        assertEquals("1234", tx.sourceAccountLast4)
        assertEquals("2026-09-26T20:08", tx.occurredAt.toString())
        assertTrue(tx.requiresReview)
        assertFalse(tx.deterministic)
        assertFalse(tx.timeFromSource)
    }

    @Test
    fun otherReceivedWordingWithoutDateUsesSmsTime() {
        val raw = "Bancolombia: Recibiste un pago de NOMINA PRUEBA por \$1,500,000.00 en tu producto 1234."
        val tx = (parse(raw) as ParseResult.Success).transaction
        assertEquals(TxType.INCOME, tx.type)
        assertEquals(150_000_000L, tx.amountMinor)
        assertTrue(tx.timeFromSource)
    }

    @Test
    fun internationalDepositNeedsAmount() {
        val raw = "Bancolombia informa que la transferencia internacional fue depositada en tu cuenta " +
            "de manera exitosa. Inquietudes al 01800000000. "
        assertEquals(
            SanitizationResult.Sanitized(BancolombiaIncomeTemplate.INTERNATIONAL_SAFE),
            MessageMasker.sanitize(raw)
        )
        assertEquals(ParseResult.Failure(ParseFailure.MISSING_AMOUNT), parse(raw))
    }

    @Test
    fun transferWithoutBankPrefixIsExpense() {
        val raw = "Transferiste \$28,500.00 desde tu cuenta *1234 a la cuenta *3000000000 el 26/09/26 a las 14:59. " +
            "¿Dudas? Llamanos al 018000000000. Estamos cerca."
        val tx = (parse(raw) as ParseResult.Success).transaction
        assertEquals(TxType.EXPENSE, tx.type)
        assertEquals(2_850_000L, tx.amountMinor)
        assertTrue(tx.deterministic)
    }

    @Test
    fun paymentWithoutBankPrefixIsExpenseAndDropsMerchantAndPhone() {
        val raw = "Pagaste \$123,390.00 a FIDUCIARIA DE PRUEBA desde tu producto 1234 " +
            "el 28/09/2026 12:39:50. ¿Dudas? Llamanos al 6040000000. Estamos cerca"
        val safe = MessageMasker.sanitize(raw) as SanitizationResult.Sanitized
        assertFalse(safe.body.contains("FIDUCIARIA"))
        assertFalse(safe.body.contains("6040000000"))
        val tx = (parse(raw) as ParseResult.Success).transaction
        assertEquals(TxType.EXPENSE, tx.type)
        assertEquals(12_339_000L, tx.amountMinor)
        assertEquals("1234", tx.sourceAccountLast4)
        assertEquals("2026-09-28T12:39:50", tx.occurredAt.toString())
        assertTrue(tx.deterministic)
    }

    @Test
    fun receivedWithoutAccountStaysMetadataOnly() {
        val raw = "Bancolombia: recibiste \$5,000.00 gracias"
        assertTrue(MessageMasker.sanitize(raw) is SanitizationResult.MetadataOnly)
    }
}
