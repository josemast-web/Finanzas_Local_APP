package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Synthetic SMS. Only the destination following the key may supply a short display label. */
class TransferPayeeTest {
    private val start =
        "Bancolombia: Transferiste \$10,000.00 a la llave prueba@example.invalid desde tu cuenta *1234 a "
    private val end = " el 12/10/2026 a las 11:40."

    @Test
    fun namedKeysKeepOnlyFirstNameAndInitials() {
        val other = "Bancolombia: Luis, transferiste \$10,000.00 de tu producto *1234 a la llave 0000000000 de "
        for (prefix in listOf(start, other)) {
            val safe = MessageMasker.sanitize(prefix + "Ana María Pérez Ruiz" + end) as SanitizationResult.Sanitized
            assertEquals("ANA M. P. R.", safe.merchant)
            assertEquals(
                "Bancolombia: Transferiste \$10,000.00 desde tu cuenta *1234 a una llave el 12/10/2026 a las 11:40",
                safe.body
            )
            val msg = SanitizedMessage("bancolombia", CaptureSource.SMS, safe.body, 0, 0, safe.merchant)
            val result = BancolombiaParser(AmountFormat.US).parse(msg) as ParseResult.Success
            assertEquals(safe.merchant, result.transaction.merchant)
            assertEquals(1_000_000L, result.transaction.amountMinor)
            assertNull(result.transaction.counterpartyLast4)
            assertEquals(TxType.EXPENSE, result.transaction.type)
        }
    }

    @Test
    fun neverUsesKeysContactsCodesOrInferredIdentitiesAsNames() {
        for (value in listOf("Ana 123456", "ana@ejemplo.invalid", "CLAVE TEMPORAL", "LA CUENTA", "1234", "A")) {
            val safe = MessageMasker.sanitize(start + value + end)
            assertNull((safe as? SanitizationResult.Sanitized)?.merchant)
        }
        val text = "Bancolombia: Transferiste \$10,000.00 desde tu cuenta *1234 a la cuenta *5678" + end
        val safe = MessageMasker.sanitize(text) as SanitizationResult.Sanitized
        assertNull(safe.merchant)
        assertTrue(safe.body.contains("*5678"))
        val msg = SanitizedMessage("bancolombia", CaptureSource.SMS, safe.body, 0, 0, "ANA P.")
        assertNull((BancolombiaParser(AmountFormat.US).parse(msg) as ParseResult.Success).transaction.merchant)
    }
}
