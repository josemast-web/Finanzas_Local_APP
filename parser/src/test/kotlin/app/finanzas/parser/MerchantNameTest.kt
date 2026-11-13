package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** MER-01/02: synthetic merchants only; evidence remains masked. */
class MerchantNameTest {
    @Test
    fun normalizesBeforeTruncationWithoutLeavingIdentifierFragments() {
        assertEquals("TIENDA 123 NORTE", MerchantName.normalize("  tienda  123  1234567890 norte  "))
        assertNull(MerchantName.normalize(" 123456 "))
        assertEquals(60, MerchantName.normalize("a".repeat(100))?.length)
        val name = MerchantName.normalize("a".repeat(58) + "1234567")
        assertEquals("A".repeat(58), name)
        assertEquals(name, MerchantName.normalize(name))
    }

    @Test
    fun supportedTemplatesReturnStructuredMerchantsWithoutChangingEvidence() {
        val examples = listOf(
            "Bancolombia: Pagaste \$1,234.00 a TIENDA 123456 PRUEBA desde tu producto 1234 el 09/11/2026 09:08:34.",
            "Bancolombia: Compraste \$1.234,00 en TIENDA 123456 PRUEBA con tu T.Deb *5678, el 08/09/2026 a las 22:40."
        )
        examples.forEach { raw ->
            val safe = MessageMasker.sanitize(raw) as SanitizationResult.Sanitized
            assertEquals("TIENDA PRUEBA", safe.merchant)
            assertFalse(safe.body.contains("TIENDA"))
            val parsed = BancolombiaParser(
                AmountFormat.US
            ).parse(
                SanitizedMessage("bancolombia", CaptureSource.SMS, safe.body, 1000, 2000, safe.merchant)
            ) as ParseResult.Success
            assertEquals("TIENDA PRUEBA", parsed.transaction.merchant)
            assertEquals(safe.body, (MessageMasker.sanitize(safe.body) as SanitizationResult.Sanitized).body)
            assertNull((MessageMasker.sanitize(safe.body) as SanitizationResult.Sanitized).merchant)
        }
    }
}
