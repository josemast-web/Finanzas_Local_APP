package app.finanzas.capture

import app.finanzas.parser.AmountFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// Synthetic values only; none is a real bank sender code or package.
class SourceRulesTest {
    @Test
    fun normalizesSmsSender() {
        assertEquals("ABC12", SourceRules.normalizeSmsSender(" abc 12 "))
        assertNull(SourceRules.normalizeSmsSender("   "))
        assertNull(SourceRules.normalizeSmsSender(null))
    }

    @Test
    fun discoveryStoresOnlyShortOrAlphanumericSenders() {
        assertTrue(SourceRules.isStorableSmsCandidate("12345"))
        assertTrue(SourceRules.isStorableSmsCandidate("TESTBANK"))
        assertFalse(SourceRules.isStorableSmsCandidate("3001234567"))
        assertFalse(SourceRules.isStorableSmsCandidate("+573001234567"))
        assertFalse(SourceRules.isStorableSmsCandidate("12"))
    }

    @Test
    fun manualEnrollmentAcceptsLongerDigitCodes() {
        assertTrue(SourceRules.isValidManualSmsSender("1234567"))
        assertFalse(SourceRules.isValidManualSmsSender("1234567890123456"))
        assertFalse(SourceRules.isValidManualSmsSender("+57300"))
    }

    @Test
    fun validatesPackageNames() {
        assertTrue(SourceRules.isValidPackage("com.example.app"))
        assertFalse(SourceRules.isValidPackage("example"))
        assertFalse(SourceRules.isValidPackage("com..app"))
        assertFalse(SourceRules.isValidPackage("1com.app"))
    }

    @Test
    fun sanitizesLabels() {
        assertEquals("Mi banco", SourceRules.sanitizeLabel("  Mi banco "))
        assertEquals("Ab", SourceRules.sanitizeLabel("A\u0007b"))
        assertNull(SourceRules.sanitizeLabel("   "))
        assertNull(SourceRules.sanitizeLabel("x".repeat(SourceRules.MAX_LABEL_LENGTH + 1)))
    }

    @Test
    fun codecRoundTripAndRejectsInvalidRows() {
        val source = EnrolledSource(CaptureRoute.NOTIFICATION, "com.example.app", "Ejemplo")
        assertEquals(source, SourceCodec.decode(SourceCodec.encode(source)))
        assertNull(SourceCodec.decode("SMS\t3001234567890123\tX"))
        assertNull(SourceCodec.decode("UNKNOWN\t12345\tX"))
        assertNull(SourceCodec.decode("SMS\t12345"))
        // Phase 0 rows (3 fields) still decode, without bank or format.
        assertEquals(EnrolledSource(CaptureRoute.SMS, "12345", "Banco"), SourceCodec.decode("SMS\t12345\tBanco"))
        val full = EnrolledSource(CaptureRoute.SMS, "12345", "Banco", SupportedBanks.BANCOLOMBIA, AmountFormat.CO)
        assertEquals(full, SourceCodec.decode(SourceCodec.encode(full)))
    }
}
