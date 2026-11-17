package app.finanzas.domain

import app.finanzas.parser.AmountFormat
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StatementTest {
    private val first = LocalDate.of(2026, 1, 2)
    private val mapping =
        StatementMapping(0, 1, 2, null, StatementDate.ISO, AmountFormat.CO, StatementDirection.POSITIVE_CREDIT)

    @Test
    fun duplicateUsesOriginalBytesAndAccountScopedLookup() {
        val original = checkNotNull(StatementCsv.read("Fecha;Detalle;Importe\n2026-01-02;Prueba;-123,45".toByteArray()))
        val same = checkNotNull(StatementCsv.read("Fecha;Detalle;Importe\n2026-01-02;Prueba;-123,45".toByteArray()))
        val changed =
            checkNotNull(StatementCsv.read("Fecha;Detalle;Importe\r\n2026-01-02;Prueba;-123,45".toByteArray()))
        assertTrue(StatementMatching.duplicate(same.sha256, original.sha256))
        assertFalse(StatementMatching.duplicate(changed.sha256, original.sha256))
        assertFalse(StatementMatching.duplicate(same.sha256, null))
    }

    @Test
    fun exactBeforeAdjacentAndEveryLedgerMovementUsedAtMostOnce() {
        val lines = listOf(line(2, 0), line(3, 1), line(4, 4), line(5, 7), line(6, 7))
        val ledger =
            listOf(
                tx("exact", 1),
                tx("outside", 2, debit = false),
                tx("adjacent", 5),
                tx("one-only", 7),
                tx("too-far", 9)
            )
        val result = StatementMatching.compare(lines, ledger, emptyList(), first..first.plusDays(8))
        assertEquals(
            mapOf(3 to "exact", 4 to "adjacent", 5 to "one-only"),
            result.matched.associate {
                it.line.row to
                    it.movement.id
            }
        )
        assertEquals(listOf(2, 6), result.missingInApp.map { it.row })
        assertEquals(listOf("outside"), result.missingInStatement.map { it.id })
    }

    @Test
    fun amountMismatchesAndTombstonesCannotBeCreatedAsNew() {
        val lines = listOf(line(2, 0), line(3, 4), line(4, 8))
        val ledger = listOf(tx("different", 1).copy(amountMinor = 110), tx("ambiguous-a", 7), tx("ambiguous-b", 9))
            .map { if (it.id.startsWith("ambiguous")) it.copy(amountMinor = 120) else it }
        val result = StatementMatching.compare(lines, ledger, listOf(tx("deleted", 4)), first..first.plusDays(9))
        assertEquals(listOf("different"), result.amountMismatches.map { it.movement.id })
        assertEquals(listOf(3, 4), result.needsReview.map { it.row })
        assertTrue(result.missingInApp.isEmpty())
        assertEquals(listOf("ambiguous-a", "ambiguous-b"), result.missingInStatement.map { it.id })
    }

    @Test
    fun quotedFieldsAndExplicitDebitCreditAreStrict() {
        val input =
            "\uFEFFFecha;Detalle;Débito;Abono\r\n2026-01-02;\"Prueba;\n\"\"tienda\"\" 12345678\";1.234,56;0\r\n" +
                "2026-01-03;Prueba;;20,00"
        val doc = checkNotNull(StatementCsv.read(input.toByteArray()))
        val split = mapping.copy(creditColumn = 3, direction = StatementDirection.DEBIT_CREDIT)
        val rows = (StatementCsv.parse(doc, split) as StatementParse.Ok).lines
        assertEquals(';', doc.delimiter)
        assertEquals(123_456L, rows[0].amountMinor)
        assertTrue(rows[0].debit)
        assertEquals("PRUEBA TIENDA", rows[0].description)
        assertEquals(2_000L, rows[1].amountMinor)
        assertFalse(rows[1].debit)
        assertEquals(StatementParse.InvalidRow(2), StatementCsv.parse(doc, split.copy(amountFormat = AmountFormat.US)))
        assertEquals(StatementParse.InvalidMapping, StatementCsv.parse(doc, split.copy(dateColumn = 2)))
        assertNull(StatementCsv.read("a;b;c\n1;\"unfinished;2".toByteArray()))
        assertEquals(split, StatementMapping.decode(split.encode()))
        assertNull(StatementMapping.decode(split.encode().replace("|3|", "|xxx|")))
    }

    @Test
    fun signedRowsRejectInvalidDatesExcessPrecisionAndOverflow() {
        val inputs = listOf("2026-02-29;-25", "2026-01-02;-1,234", "2026-01-02;-92233720368547758,08")
        for (input in inputs) {
            val doc = checkNotNull(StatementCsv.read("Fecha;Importe;Descripción\n$input;Prueba".toByteArray()))
            assertEquals(
                StatementParse.InvalidRow(2),
                StatementCsv.parse(doc, mapping.copy(amountColumn = 1, descriptionColumn = 2))
            )
        }
    }

    private fun line(row: Int, plusDays: Long) = StatementLine(row, first.plusDays(plusDays), 100, true)

    private fun tx(id: String, plusDays: Long, debit: Boolean = true) =
        StatementMovement(id, first.plusDays(plusDays), 100, debit)
}
