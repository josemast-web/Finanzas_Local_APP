package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Synthetic text following the two visible screenshot structures; no real recipient is included. */
class NotificationTransferParserTest {
    private val postedAt = 1_762_727_880_000L

    @Test
    fun nequiSuccessKeepsOnlyAmountAndUsesPostTime() {
        val raw = "Envío de plata exitoso\n" +
            "Te contamos que el envío de plata por \$1.000 fue exitoso. " +
            "Puedes revisar en tus movimientos el detalle del envío."
        val safe = NotificationTransferMasker.sanitize("nequi", raw)
        assertEquals(SanitizationResult.Sanitized("Nequi: Envio de plata exitoso \$1.000"), safe)
        val parsed = NotificationTransferParser("nequi", AmountFormat.CO).parse(
            SanitizedMessage(
                "nequi",
                CaptureSource.NOTIFICATION,
                (safe as SanitizationResult.Sanitized).body,
                postedAt,
                postedAt
            )
        ) as ParseResult.Success
        assertEquals(100_000L, parsed.transaction.amountMinor)
        assertNull(parsed.transaction.sourceAccountLast4)
        assertTrue(parsed.transaction.timeFromSource)
        assertEquals(TxType.TRANSFER_OUT, parsed.transaction.type)
    }

    @Test
    fun nuSuccessDropsRecipientAndRejectsWrongFormat() {
        val raw = "Enviaste \$2.000,00\nLe enviaste a NOMBRE PRUEBA en su cuenta de Bancolombia."
        val safe = NotificationTransferMasker.sanitize("nu", raw) as SanitizationResult.Sanitized
        assertEquals("Nu: Enviaste \$2.000,00", safe.body)
        assertFalse(safe.body.contains("NOMBRE"))
        val message = SanitizedMessage("nu", CaptureSource.NOTIFICATION, safe.body, postedAt, postedAt)
        val parsed = NotificationTransferParser("nu", AmountFormat.CO).parse(message) as ParseResult.Success
        assertEquals(200_000L, parsed.transaction.amountMinor)
        assertEquals(
            ParseResult.Failure(ParseFailure.INVALID_AMOUNT),
            NotificationTransferParser("nu", AmountFormat.US).parse(message)
        )
    }

    @Test
    fun renderingDifferencesAndOtherDestinationsStillMatch() {
        val nequiBody = "Te contamos que el envío de plata por \$1.000 fue exitoso.  " +
            "Puedes revisar en tus movimientos el detalle del envío."
        val nequiSafe = SanitizationResult.Sanitized("Nequi: Envio de plata exitoso \$1.000")
        assertEquals(nequiSafe, NotificationTransferMasker.sanitize("nequi", "Envío de plata exitoso\r\n$nequiBody"))
        assertEquals(nequiSafe, NotificationTransferMasker.sanitize("nequi", nequiBody))
        assertEquals(
            SanitizationResult.Sanitized("Nu: Enviaste \$150.000,00"),
            NotificationTransferMasker.sanitize(
                "nu",
                "Enviaste \$ 150.000,00\nLe enviaste a Jos*** Dav**** en su cuenta de Nequi."
            )
        )
        assertEquals(
            SanitizationResult.Sanitized("Nu: Enviaste \$2.000,00"),
            NotificationTransferMasker.sanitize(
                "nu",
                "Enviaste \$2.000,00\nLe enviaste a X en su cuenta de Otro banco."
            )
        )
    }

    @Test
    fun maskedRecipientWithThreeNamesMatchesNuScreenshotShape() {
        val raw = "Enviaste \$2.000,00\nLe enviaste a AAA*** BBB**** CCC***** en su cuenta de Bancolombia."
        val safe = NotificationTransferMasker.sanitize("nu", raw)
        assertEquals(SanitizationResult.Sanitized("Nu: Enviaste \$2.000,00"), safe)
        assertFalse((safe as SanitizationResult.Sanitized).body.contains("AAA"))
    }

    @Test
    fun codeLikeDigitsAndFailedOrRequestedActionsStayMetadataOnly() {
        // Changed in parser v2: short "Enviaste/Recibiste $X" texts are how many notifications look,
        // so they now parse and go to review. Digits that may be a code still block parsing.
        assertTrue(
            NotificationTransferMasker.sanitize(
                "nu",
                "Enviaste \$2.000,00\nLe enviaste a PRUEBA 123456 en su cuenta de Bancolombia."
            ) is SanitizationResult.MetadataOnly
        )
        listOf(
            "Tu envío de \$5.000 no fue exitoso",
            "PERSONA te pidió \$5.000",
            "Recarga \$5.000 y gana",
            "Tu código es 123456 para enviar \$5.000",
            "Enviaste \$5.000 y recibiste \$2.000",
            "Recibiste \$5.000 y pagaste \$5.000",
            "Tu pago de \$5.000 está pendiente"
        ).forEach { text ->
            assertTrue(NotificationTransferMasker.sanitize("nequi", text) is SanitizationResult.MetadataOnly, text)
        }
    }

    @Test
    fun genericWordingsKeepOnlyActionAndAmount() {
        val cases = listOf(
            Triple("nequi", "Nequi\nRecibiste \$50.000 de PERSONA PRUEBA", "Nequi: Recibiste \$50.000"),
            Triple("nequi", "¡Te llegó plata!\nPERSONA te envió \$20.000", "Nequi: Recibiste \$20.000"),
            Triple("nequi", "Pagaste \$12.500 en TIENDA PRUEBA", "Nequi: Pagaste \$12.500"),
            Triple("nequi", "Le enviaste \$8.000 a PERSONA PRUEBA", "Nequi: Enviaste \$8.000"),
            Triple("nu", "Transferencia recibida\nRecibiste \$100.000,00 de PERSONA", "Nu: Recibiste \$100.000,00"),
            Triple("nu", "Compra aprobada\nCompra aprobada por \$45.900,00 en COMERCIO", "Nu: Pagaste \$45.900,00"),
            Triple("nu", "Enviaste \$2.000,00", "Nu: Enviaste \$2.000,00")
        )
        cases.forEach { (bank, raw, expected) ->
            val safe = NotificationTransferMasker.sanitize(bank, raw)
            assertEquals(SanitizationResult.Sanitized(expected), safe, raw)
            assertTrue(NotificationTransferMasker.isSafeEvidence(bank, expected))
            assertFalse(expected.contains("PERSONA") || expected.contains("TIENDA") || expected.contains("COMERCIO"))
        }
    }

    @Test
    fun genericIncomeAndPaymentRequireReview() {
        fun parse(bank: String, body: String) = (
            NotificationTransferParser(bank, AmountFormat.CO).parse(
                SanitizedMessage(bank, CaptureSource.NOTIFICATION, body, postedAt, postedAt)
            ) as ParseResult.Success
            ).transaction
        val income = parse("nequi", "Nequi: Recibiste \$50.000")
        assertEquals(TxType.INCOME, income.type)
        assertEquals(5_000_000L, income.amountMinor)
        assertTrue(income.requiresReview)
        val payment = parse("nu", "Nu: Pagaste \$45.900,00")
        assertEquals(TxType.EXPENSE, payment.type)
        assertEquals(CounterpartyKind.MERCHANT, payment.counterpartyKind)
        assertTrue(payment.requiresReview)
        assertFalse(parse("nu", "Nu: Enviaste \$2.000,00").requiresReview)
    }
}
