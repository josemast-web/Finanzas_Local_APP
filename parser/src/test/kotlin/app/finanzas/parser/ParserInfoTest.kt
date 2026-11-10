package app.finanzas.parser

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ParserInfoTest {
    @Test
    fun versionIsAsciiAndNotBlank() {
        assertTrue(ParserInfo.VERSION.isNotBlank())
        assertTrue(ParserInfo.VERSION.all { it.code in 0x20..0x7E })
    }
}
