package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

// Ported from reference/tests/ParserUtilityTests.kt without weakening any case (PAR-01..03).
class AmountNormalizerTest {
    @ParameterizedTest(name = "amount/{0}")
    @MethodSource("cases")
    fun normalizes(id: String, text: String, format: AmountFormat, expected: Long?) {
        assertEquals(expected, AmountNormalizer.toMinorUnits(text, format), id)
    }

    companion object {
        @JvmStatic
        fun cases(): List<Arguments> = listOf(
            Arguments.of("us", "\$45,000.00", AmountFormat.US, 4500000L),
            Arguments.of("co", "\$45.000,00", AmountFormat.CO, 4500000L),
            Arguments.of("integer", "COP 5000", AmountFormat.US, 500000L),
            Arguments.of("cent", "\$0.01", AmountFormat.US, 1L),
            Arguments.of("zero", "\$0", AmountFormat.US, 0L),
            Arguments.of("one-decimal", "\$5.5", AmountFormat.US, 550L),
            Arguments.of("empty", "", AmountFormat.US, null),
            Arguments.of("missing-marker", "5000", AmountFormat.US, null),
            Arguments.of("negative", "\$-5", AmountFormat.US, null),
            Arguments.of("plus", "\$+5", AmountFormat.US, null),
            Arguments.of("exponent", "\$5e3", AmountFormat.US, null),
            Arguments.of("wrong-currency", "USD 5", AmountFormat.US, null),
            Arguments.of("internal-space", "\$5 000", AmountFormat.US, null),
            Arguments.of("bad-grouping", "\$12,34.00", AmountFormat.US, null),
            Arguments.of("precision", "\$0.001", AmountFormat.US, null),
            Arguments.of("empty-fraction", "\$5.", AmountFormat.US, null),
            Arguments.of("ambiguous-auto", "\$1.234", AmountFormat.AUTO_STRICT, null),
            Arguments.of("known-co", "\$1.234", AmountFormat.CO, 123400L),
            Arguments.of("auto-int", "\$1234", AmountFormat.AUTO_STRICT, 123400L),
            Arguments.of("auto-decimal", "\$12,50", AmountFormat.AUTO_STRICT, 1250L),
            Arguments.of("too-long", "\$" + "9".repeat(100), AmountFormat.US, null),
            Arguments.of("overflow-whole", "\$92233720368547759", AmountFormat.US, null)
        )
    }
}
