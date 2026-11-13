package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// Ported from reference/tests/ParserUtilityTests.kt (SAN-01..04, PAR-04..06). Synthetic identifiers only.
class SanitizerAndParserTest {
    private fun transfer(src: String = "1234", dst: String = "XXXXXX2233") =
        "Bancolombia: Transferiste \$5,000.00 desde tu cuenta *$src " +
            "a la cuenta *$dst el 25/10/26 a las 10:21"

    private fun message(body: String) = SanitizedMessage("bancolombia", CaptureSource.SMS, body, 1, 2)

    @Test
    fun fullIdentifiersAreMaskedAndStillParse() {
        val original = transfer("0".repeat(7) + "1234", "3" + "0".repeat(5) + "2233")
        val output = MessageMasker.sanitize(original)
        assertTrue(output is SanitizationResult.Sanitized)
        val body = (output as SanitizationResult.Sanitized).body
        assertFalse(body.contains("3" + "0".repeat(5) + "2233"))
        val parsed = BancolombiaParser(AmountFormat.US).parse(message(body))
        assertTrue(parsed is ParseResult.Success)
        assertEquals(CounterpartyKind.UNKNOWN, (parsed as ParseResult.Success).transaction.counterpartyKind)
    }

    @Test
    fun sanitizeIsIdempotent() {
        val first = MessageMasker.sanitize(transfer())
        assertTrue(first is SanitizationResult.Sanitized)
        assertEquals(first, MessageMasker.sanitize((first as SanitizationResult.Sanitized).body))
    }

    @Test
    fun supportFooterIsRemoved() {
        val footer = ". ¿Dudas? Llamanos al " + "0".repeat(12) + ". Estamos cerca."
        val output = MessageMasker.sanitize(transfer() + footer)
        assertEquals(SanitizationResult.Sanitized(transfer()), output)
    }

    @Test
    fun screenshotStylePaymentDropsMerchantAndSupportPhone() {
        val raw = "Bancolombia: Pagaste \$1,234.00 a COMERCIO DE PRUEBA desde tu producto 1234 " +
            "el 28/10/2026 07:33:11. ¿Dudas? Llamanos al 6000000000. Estamos cerca"
        val sanitized = MessageMasker.sanitize(raw) as SanitizationResult.Sanitized
        assertEquals(
            "Bancolombia: Pagaste \$1,234.00 desde tu producto *1234 el 28/10/2026 07:33:11",
            sanitized.body
        )
        assertFalse(sanitized.body.contains("COMERCIO"))
        assertFalse(sanitized.body.contains("6000000000"))
        assertEquals(sanitized.copy(merchant = null), MessageMasker.sanitize(sanitized.body))
        val parsed = BancolombiaParser(AmountFormat.US).parse(message(sanitized.body)) as ParseResult.Success
        assertEquals(TxType.EXPENSE, parsed.transaction.type)
        assertTrue(parsed.transaction.deterministic)
        assertEquals("2026-10-28T07:33:11", parsed.transaction.occurredAt.toString())
    }

    @Test
    fun screenshotStyleTransferMasksLongDestination() {
        val raw = "Bancolombia: Transferiste \$6,000.00 desde tu cuenta *1234 " +
            "a la cuenta *9000004321 el 06/11/26 a las 21:31. ¿Dudas? " +
            "Llamanos al 018000000000. Estamos cerca."
        val sanitized = MessageMasker.sanitize(raw) as SanitizationResult.Sanitized
        assertFalse(sanitized.body.contains("9000004321"))
        assertFalse(sanitized.body.contains("018000000000"))
        val parsed = BancolombiaParser(AmountFormat.US).parse(message(sanitized.body)) as ParseResult.Success
        assertEquals(TxType.EXPENSE, parsed.transaction.type)
        assertTrue(parsed.transaction.deterministic)
        assertEquals(600_000L, parsed.transaction.amountMinor)
        assertEquals("4321", parsed.transaction.counterpartyLast4)
    }

    @Test
    fun paymentFooterIsOptionalButExtraTextIsRejected() {
        val missingFooter = "Bancolombia: Pagaste \$1,234.00 a COMERCIO DE PRUEBA " +
            "desde tu producto 1234 el 28/10/2026 07:33:11"
        val expected = "Bancolombia: Pagaste \$1,234.00 desde tu producto *1234 el 28/10/2026 07:33:11"
        assertEquals(
            SanitizationResult.Sanitized(expected, merchant = "COMERCIO DE PRUEBA"),
            MessageMasker.sanitize(missingFooter)
        )
        assertEquals(
            SanitizationResult.Sanitized(expected, merchant = "COMERCIO DE PRUEBA"),
            MessageMasker.sanitize(missingFooter + ". Dudas? Llámanos al 6000000000. Estamos cerca.")
        )
        val mixed = missingFooter + ". ¿Dudas? Llamanos al 6000000000. Estamos cerca Codigo 123456"
        assertTrue(MessageMasker.sanitize(mixed) is SanitizationResult.MetadataOnly)
    }

    @Test
    fun paymentMerchantWithSymbolsIsDropped() {
        val raw = "Bancolombia: Pagaste \$20,000.00 a TIENDA D1 #123 *CENTRO: desde tu producto 1234 " +
            "el 05/11/2026 10:09:47. ¿Dudas? Llamanos al 6000000000. Estamos cerca"
        val sanitized = MessageMasker.sanitize(raw) as SanitizationResult.Sanitized
        assertFalse(sanitized.body.contains("TIENDA"))
        assertEquals("Bancolombia: Pagaste \$20,000.00 desde tu producto *1234 el 05/11/2026 10:09:47", sanitized.body)
    }

    @Test
    fun knownOtpIsDropped() {
        assertTrue(
            MessageMasker.sanitize("Bancolombia: Tu codigo de seguridad es 000000.") is SanitizationResult.Dropped
        )
    }

    @Test
    fun unknownMixedOversizedAndMalformedAreMetadataOnly() {
        assertTrue(MessageMasker.sanitize("Unknown personal content") is SanitizationResult.MetadataOnly)
        assertTrue(MessageMasker.sanitize(transfer() + " Codigo 000000.") is SanitizationResult.MetadataOnly)
        assertTrue(MessageMasker.sanitize("x".repeat(16001)) is SanitizationResult.MetadataOnly)
        assertTrue(MessageMasker.sanitize(transfer(dst = "12XX2233")) is SanitizationResult.MetadataOnly)
    }

    @Test
    fun unmaskedIdentifierIsRejectedAtParserBoundary() {
        val parsed = BancolombiaParser(AmountFormat.US).parse(message(transfer(dst = "0".repeat(6) + "2233")))
        assertEquals(ParseResult.Failure(ParseFailure.UNSAFE_IDENTIFIER), parsed)
    }

    @Test
    fun unsanitizedFooterDoesNotParse() {
        val raw = transfer() + ". Dudas? Llamanos al " + "0".repeat(12) + ". Estamos cerca."
        assertTrue(BancolombiaParser(AmountFormat.US).parse(message(raw)) is ParseResult.Failure)
    }

    @Test
    fun modelBoundariesFail() {
        assertThrows(IllegalArgumentException::class.java) { message("x".repeat(16001)) }
        assertThrows(IllegalArgumentException::class.java) {
            SanitizedMessage("bancolombia", CaptureSource.SMS, transfer(), -1, 2)
        }
    }

    @Test
    fun dateNormalizerIsStrict() {
        assertEquals("2000-01-01T00:00", DateNormalizer.parse("01/01/00", "0:00")?.toString())
        assertEquals("2099-12-31T23:59", DateNormalizer.parse("31/12/99", "23:59")?.toString())
        assertNull(DateNormalizer.parse("01/00/26", "1:00"))
        assertNull(DateNormalizer.parse("25/10/26x", "1:00"))
        assertEquals("2026-10-28T07:33:11", DateNormalizer.parse("28/10/2026", "07:33:11")?.toString())
        assertNull(DateNormalizer.parse("28/10/2026", "07:33:60"))
    }

    @Test
    fun registryRejectsDuplicateBank() {
        assertThrows(IllegalArgumentException::class.java) {
            ParserRegistry(listOf(BancolombiaParser(AmountFormat.US), BancolombiaParser(AmountFormat.CO)))
        }
    }
}
