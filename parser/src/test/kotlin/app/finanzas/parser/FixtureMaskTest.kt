package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FixtureMaskTest {
    @Test
    fun removesAllIdentifierDigitsAmountsDatesEmailsAndLinksBeforeTruncation() {
        val raw = "Movimiento nuevo COP 12000 cuenta *1234 teléfono +57 (300) 123-4567 " +
            "el 16/11/2026 ref AB123CD nombre@ejemplo.test https://ejemplo.test/secret/9876 ftp://privado.test/ref"
        val masked = checkNotNull(MessageMasker.maskForFixture(raw)).text
        assertFalse(masked.any(Char::isDigit))
        listOf("1234", "12000", "300", "2026", "nombre@", "ejemplo.test", "secret", "privado.test").forEach {
            assertFalse(masked.contains(it))
        }
        assertEquals(masked, MessageMasker.maskForFixture(masked)?.text)
    }

    @Test
    fun masksUnicodeAndSupplementaryDigitsAndNeverRetainsSuffixes() {
        val masked = checkNotNull(MessageMasker.maskForFixture("COP ١٢٣ १२३ 𝟙𝟚𝟛 cuenta XX2233"))
        assertFalse(masked.text.codePoints().anyMatch(Character::isDigit))
        assertFalse(masked.text.contains("2233"))
    }

    @Test
    fun rejectsSecurityTextBlankAndOversizedInputAndBoundsOutput() {
        listOf("COP 100 código 123456", "COP 100 OTP 1234", "clave 1234", "contraseña 1234", "token 1234").forEach {
            assertNull(MessageMasker.maskForFixture(it))
        }
        assertNull(MessageMasker.maskForFixture(" "))
        assertNull(MessageMasker.maskForFixture("a".repeat(16_001)))
        assertEquals(300, MessageMasker.maskForFixture("a".repeat(299) + "1234567890")?.text?.length)
    }

    @Test
    fun exportMaskDoesNotChangeEvidenceSanitization() {
        val unknown = "Bancolombia: Movimiento nuevo COP 12000 cuenta 12345678"
        assertEquals(SanitizationResult.MetadataOnly("UNSUPPORTED_SANITIZER"), MessageMasker.sanitize(unknown))
        val safe = "Bancolombia: Pagaste \$1,000.00 desde tu producto *1234 el 10/11/2026 10:00:00"
        assertEquals(safe, (MessageMasker.sanitize(safe) as SanitizationResult.Sanitized).body)
        assertFalse(checkNotNull(MessageMasker.maskForFixture(safe)).text.contains("1234"))
    }
}
