package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Synthetic coverage for the four owner-supplied structures; no real identifiers. */
class BancolombiaAdditionalExpenseTest {
    private fun parse(raw: String): Pair<String, ParsedTransaction> {
        val safe = (MessageMasker.sanitize(raw) as SanitizationResult.Sanitized).body
        val result = BancolombiaParser(AmountFormat.US).parse(
            SanitizedMessage("bancolombia", CaptureSource.SMS, safe, 1_000L, 2_000L)
        ) as ParseResult.Success
        return safe to result.transaction
    }

    @Test
    fun fourExpenseStructuresNormalizeAmountsAndTimes() {
        val payment = parse(
            "Bancolombia: Pagaste \$164,019.00 a COMERCIO PRUEBA desde tu producto 1234 " +
                "el 09/11/2026 09:08:34."
        )
        val purchase = parse(
            "Bancolombia: Compraste \$125.000,00 en COMERCIO PRUEBA " +
                "con tu T.Deb *5678, el 08/09/2026 a las 22:40."
        )
        val transfer = parse(
            "Bancolombia: Transferiste \$25,000.00 desde tu cuenta *1234 " +
                "a la cuenta *9000004321 el 07/09/26 a las 17:07."
        )
        val bill = parse(
            "Bancolombia informa pago Factura Programada EMPRESA PRUEBA " +
                "Ref 9000000000 por \$96.990,00 desde Aho*1234. 18/10/2026."
        )

        assertEquals(
            listOf(16_401_900L, 12_500_000L, 2_500_000L, 9_699_000L),
            listOf(payment, purchase, transfer, bill).map { it.second.amountMinor }
        )
        assertTrue(
            listOf(payment, purchase, transfer, bill).all {
                it.second.type == TxType.EXPENSE && it.second.deterministic
            }
        )
        assertEquals("2026-09-08T22:40", purchase.second.occurredAt.toString())
        assertEquals("5678", purchase.second.sourceCardLast4)
        assertEquals(null, purchase.second.sourceAccountLast4)
        assertEquals("2026-10-18", bill.second.occurredAt.toLocalDate().toString())
        assertTrue(bill.second.timeFromSource)
        assertEquals("1234", bill.second.sourceAccountLast4)
        assertFalse(purchase.first.contains("COMERCIO"))
        assertFalse(bill.first.contains("EMPRESA"))
        assertFalse(bill.first.contains("9000000000"))
        assertEquals("4321", transfer.second.counterpartyLast4)
    }

    @Test
    fun malformedAndUnsafeVariantsDoNotBecomeExpenses() {
        val raw = "Bancolombia: Compraste \$125.000,00 en COMERCIO PRUEBA " +
            "con tu T.Deb *5678, el 08/09/2026 a las 22:40."
        assertTrue(MessageMasker.sanitize(raw + " Codigo 123456") is SanitizationResult.MetadataOnly)
        val invalid = raw.replace("08/09/2026", "32/09/2026")
        val safe = (MessageMasker.sanitize(invalid) as SanitizationResult.Sanitized).body
        assertEquals(
            ParseResult.Failure(ParseFailure.INVALID_DATE),
            BancolombiaParser(AmountFormat.US).parse(
                SanitizedMessage("bancolombia", CaptureSource.SMS, safe, 1_000L, 2_000L)
            )
        )
        val wrongFormat = (
            MessageMasker.sanitize(raw.replace("125.000,00", "125,000.00"))
                as SanitizationResult.Sanitized
            ).body
        assertEquals(
            ParseResult.Failure(ParseFailure.INVALID_AMOUNT),
            BancolombiaParser(AmountFormat.US).parse(
                SanitizedMessage("bancolombia", CaptureSource.SMS, wrongFormat, 1_000L, 2_000L)
            )
        )
        assertEquals(
            SanitizationResult.Sanitized((MessageMasker.sanitize(raw) as SanitizationResult.Sanitized).body),
            MessageMasker.sanitize((MessageMasker.sanitize(raw) as SanitizationResult.Sanitized).body)
        )
    }

    @Test
    fun observedHelpFootersAreRemovedBeforeParsing() {
        val debit = "Bancolombia: Compraste \$125.000,00 en COMERCIO PRUEBA " +
            "con tu T.Deb *5678, el 08/09/2026 a las 22:40. " +
            "Si tienes dudas, encuentranos aqui: 6000000000 o 018000000000. Estamos cerca."
        val debitAlt = debit.substringBefore("Si tienes dudas") +
            "¿Dudas? Llamanos al 6000000000 o 018000000000. Estamos cerca"
        val bill = "Bancolombia informa pago Factura Programada EMPRESA PRUEBA Ref 9000000000 " +
            "por \$96.990,00 desde Aho*1234. 18/10/2026. Inquietudes 6000000000/018000000000."
        val payment = "Bancolombia: Pagaste \$164,019.00 a COMERCIO PRUEBA desde tu producto 1234 " +
            "el 09/11/2026 09:08:34. ¿Dudas? Llamanos al 6000000000 o 018000000000. Estamos cerca."
        val transfer = "Bancolombia: Transferiste \$25,000.00 desde tu cuenta *1234 " +
            "a la cuenta *9000004321 el 07/09/26 a las 17:07. " +
            "Con Bre-b es de una y gratis. Dudas al 018000000000."
        listOf(debit, debitAlt, bill, payment, transfer).forEach { raw ->
            val safe = (MessageMasker.sanitize(raw) as SanitizationResult.Sanitized).body
            assertFalse(safe.contains("6000000000"))
            assertFalse(safe.contains("018000000000"))
            assertTrue(
                BancolombiaParser(AmountFormat.US).parse(
                    SanitizedMessage("bancolombia", CaptureSource.SMS, safe, 1_000L, 2_000L)
                ) is ParseResult.Success
            )
        }
        assertTrue(MessageMasker.sanitize(debit + " Codigo 123456") is SanitizationResult.MetadataOnly)
    }
}
