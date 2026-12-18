package app.finanzas.domain

import app.finanzas.data.db.TimeBasis
import app.finanzas.parser.TxType
import java.time.LocalDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class EmailJsonTest {
    @Test
    fun importsExactCopAmountAndOnlySafeStructuredFields() {
        val input = row()
        val batch = parse(input, input, row(id = "distinct@example.test"))
        assertEquals(3, batch.rows.size)
        val movement = batch.rows.first()
        assertEquals(1_234_550L, movement.amountMinor)
        assertEquals(TxType.EXPENSE, movement.type)
        assertEquals("1234", movement.product?.suffix)
        assertEquals(ProductKind.DEBIT_CARD, movement.product?.kind)
        assertEquals("cat-food", movement.categoryId)
        assertEquals(LocalDateTime.of(2026, 11, 2, 10, 15, 45), movement.time.occurredAt)
        assertEquals(TimeBasis.BANK_TEXT, movement.time.basis)
        assertEquals(64, movement.alias.length)
        assertEquals(batch.rows[1].alias, movement.alias)
        assertNotEquals(batch.rows[2].alias, movement.alias)
    }

    @Test
    fun rejectsInvalidValuesAndSkipsInformationalRows() {
        val batch = parse(
            row(amount = "1.001"),
            row(amount = "92233720368547758.08"),
            row(amount = "0"),
            row(amount = "\"12.34\""),
            row(date = "31/02/26 10:00"),
            row(id = ""),
            """{"transaccion":{"contabilizar":false}}"""
        )
        assertEquals(emptyList<EmailMovement>(), batch.rows)
        assertEquals(6, batch.invalid)
        assertEquals(1, batch.excluded)
        assertNull(EmailJson.read("{}".toByteArray()))
    }

    @Test
    fun usesBogotaTimeForDateOnlyAndXoom() {
        val bill = row(date = "02/11/2026").replace("Compra con tarjeta debito", "Pago factura programada")
        val xoom = row(date = "Nov 2, 2026, 9:30 AM EDT")
            .replace("Compra con tarjeta debito", "Transferencia internacional Xoom completada")
            .replace("Egreso", "Ingreso")
            .replace("T.Deb *1234", "Bancolombia x-1-23")
        val (dated, offset) = parse(bill, xoom).rows
        assertEquals(LocalDateTime.of(2026, 11, 2, 10, 16), dated.time.occurredAt)
        assertEquals(true, dated.time.dayOnly)
        assertEquals(TimeBasis.SOURCE_FALLBACK, dated.time.basis)
        assertEquals(LocalDateTime.of(2026, 11, 2, 8, 30), offset.time.occurredAt)
        assertEquals(TxType.INCOME, offset.type)
        assertEquals("123", offset.product?.suffix)
    }

    private fun parse(vararg rows: String) = checkNotNull(
        EmailJson.read("""{"emails":[${rows.joinToString()}]}""".toByteArray())
    )

    private fun row(id: String = "same@example.test", amount: String = "12345.50", date: String = "02/11/26 10:15:45") =
        """
        {"message_id":"<$id>","date":"2026-11-02T15:16:00Z","body_text":"Private content",
         "transaccion":{"contabilizar":true,"tipo":"Compra con tarjeta debito","moneda":"COP",
                        "direccion":"Egreso","monto":$amount,"fecha_transaccion":"$date","producto":"T.Deb *1234",
                        "categoria":"Domicilios y comida","contraparte":"Private data"}}
        """.trimIndent()
}
