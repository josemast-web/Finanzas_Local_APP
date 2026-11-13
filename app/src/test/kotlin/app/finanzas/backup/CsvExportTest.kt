package app.finanzas.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// SEC-05: formula prefixes are neutralized; separators and quotes are escaped.
class CsvExportTest {
    @Test
    fun neutralizesFormulaPrefixes() {
        listOf("=1+1", "+1", "-1", "@SUM(A1)", "\tx", "\rx").forEach {
            assertEquals("'$it", CsvExport.neutralize(it))
        }
        assertEquals("Comida", CsvExport.neutralize("Comida"))
        assertEquals("", CsvExport.neutralize(""))
    }

    @Test
    fun buildsBomHeaderAndEscapedRows() {
        val row = CsvExport.Row("1 oct 2026, 10:00", "Gasto", "Confirmado", "Ahorros", "Comida", "12000,50", "=a;\"b\"")
        val text = CsvExport.build(listOf("fecha", "tipo"), listOf(row))
        assertTrue(text.startsWith(CsvExport.BOM + "fecha;tipo\r\n"))
        assertTrue(text.contains(";\"'=a;\"\"b\"\"\";;;false;0\r\n"))
        assertTrue(text.contains(";12000,50;"))
    }
}
