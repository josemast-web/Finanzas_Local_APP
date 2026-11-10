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
    fun fragmentsAndOtherActionsStayMetadataOnly() {
        assertTrue(NotificationTransferMasker.sanitize("nu", "Enviaste \$2.000,00") is SanitizationResult.MetadataOnly)
        assertTrue(NotificationTransferMasker.sanitize("nequi", "Recibiste \$1.000") is SanitizationResult.MetadataOnly)
        assertTrue(
            NotificationTransferMasker.sanitize(
                "nu",
                "Enviaste \$2.000,00\nLe enviaste a PRUEBA 123456 en su cuenta de Bancolombia."
            ) is SanitizationResult.MetadataOnly
        )
    }
}
