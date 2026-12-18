package app.finanzas.domain

import app.finanzas.data.db.TimeBasis
import app.finanzas.parser.TxType
import java.nio.charset.CharacterCodingException
import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal data class EmailBatch(val rows: List<EmailMovement>, val excluded: Int, val invalid: Int)

internal data class EmailMovement(
    val row: Int,
    val alias: String,
    val amountMinor: Long,
    val kind: EmailKind,
    val type: TxType,
    val time: EmailTime,
    val product: EmailProduct?,
    val categoryId: String?
) {
    val needsReview: Boolean
        get() = type != TxType.EXPENSE ||
            kind == EmailKind.OTHER ||
            (time.basis == TimeBasis.SOURCE_FALLBACK && !time.sameSourceDay)
}

internal enum class EmailKind(val label: String) {
    PURCHASE("Compra con tarjeta débito"),
    QR("Pago con código QR"),
    BILL("Pago de factura programada"),
    ONLINE("Pago en línea"),
    SENT("Transferencia enviada"),
    RECEIVED("Transferencia recibida"),
    XOOM("Transferencia internacional Xoom"),
    REFUND_IN_PROGRESS("Reembolso pendiente"),
    OTHER("Movimiento de correo")
}

internal data class EmailProduct(val suffix: String, val kind: ProductKind)

internal enum class ProductKind { ACCOUNT, DEBIT_CARD, MASKED_ACCOUNT, ACCOUNT_OR_DEBIT }

internal object EmailJson {
    const val MAX_BYTES = 8 * 1024 * 1024
    const val MAX_ROWS = 3_000
    const val ALIAS_NAMESPACE = "email-message-id-v1"

    private val purchase = Regex("""(?i)T\.Deb\s+\*([0-9]{4})""")
    private val account = Regex("""(?i)(?:Aho)?\*([0-9]{4})""")
    private val masked = Regex("""(?i)Bancolombia x-([0-9])-([0-9]{2})""")
    private val amount = Regex("""[0-9]{1,17}(?:\.[0-9]{1,2})?""")
    private val messageId = Regex("""[^<>\s@]+@[^<>\s@]+""")

    fun read(bytes: ByteArray): EmailBatch? {
        val root = readRoot(bytes) ?: return null
        val emails = (root["emails"] as? JsonArray)?.takeIf { it.size <= MAX_ROWS } ?: return null
        val rows = mutableListOf<EmailMovement>()
        var excluded = 0
        var invalid = 0
        emails.forEachIndexed { index, item ->
            val email = item as? JsonObject
            val tx = email?.get("transaccion") as? JsonObject
            if (tx?.flag("contabilizar") == false) {
                excluded++
            } else {
                val movement = if (email != null && tx != null) movement(index + 1, email, tx) else null
                if (movement == null) invalid++ else rows.add(movement)
            }
        }
        return EmailBatch(rows, excluded, invalid)
    }

    private fun readRoot(bytes: ByteArray): JsonObject? {
        if (bytes.size > MAX_BYTES) return null
        return try {
            val text = bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: SerializationException) {
            null
        } catch (_: CharacterCodingException) {
            null
        }
    }

    private fun movement(row: Int, email: JsonObject, tx: JsonObject): EmailMovement? {
        if (tx.flag("contabilizar") != true || tx.text("moneda") != "COP") return null
        val id = alias(email.text("message_id")) ?: return null
        val value = minor(tx["monto"] as? JsonPrimitive) ?: return null
        val kind = kind(tx.text("tipo").orEmpty())
        val category = tx.text("categoria").orEmpty().lowercase(Locale.ROOT)
        val type = type(tx.text("direccion"), category) ?: return null
        val time = EmailTime.parse(email.text("date"), tx.text("fecha_transaccion"), kind) ?: return null
        return EmailMovement(row, id, value, kind, type, time, product(tx.text("producto"), kind), categoryId(category))
    }

    private fun kind(name: String): EmailKind = when (name.lowercase(Locale.ROOT)) {
        "compra con tarjeta debito" -> EmailKind.PURCHASE
        "pago con codigo qr" -> EmailKind.QR
        "pago factura programada" -> EmailKind.BILL
        "pago pse / en linea" -> EmailKind.ONLINE
        "transferencia enviada (bre-b llave)", "transferencia enviada (cuenta)" -> EmailKind.SENT
        "transferencia recibida (bre-b llave)", "transferencia recibida (cuenta)" -> EmailKind.RECEIVED
        "transferencia internacional xoom completada" -> EmailKind.XOOM
        "reembolso pendiente" -> EmailKind.REFUND_IN_PROGRESS
        else -> EmailKind.OTHER
    }

    private fun type(direction: String?, category: String): TxType? = when (direction) {
        "Egreso" -> when (category) {
            "transferencia a cuenta propia", "fiducia / inversion" -> TxType.TRANSFER_OUT
            else -> TxType.EXPENSE
        }
        "Ingreso" -> when (category) {
            "transferencia desde cuenta propia" -> TxType.TRANSFER_IN
            "reembolso de comercio" -> TxType.REFUND
            else -> TxType.INCOME
        }
        else -> null
    }

    private fun categoryId(category: String): String? = when (category) {
        "domicilios y comida", "supermercado", "restaurantes y comida" -> "cat-food"
        "servicios - internet y telefonia", "servicios publicos - gas" -> "cat-utilities"
        "otras compras", "compras en linea" -> "cat-shopping"
        "seguridad social (pila)" -> "cat-health"
        "educacion y papeleria" -> "cat-education"
        "transporte" -> "cat-transport"
        "ingreso internacional (xoom)", "ingresos de terceros" -> "cat-other-income"
        else -> null
    }

    private fun product(value: String?, kind: EmailKind): EmailProduct? {
        if (value == null) return null
        purchase.matchEntire(value)?.let { return EmailProduct(it.groupValues[1], ProductKind.DEBIT_CARD) }
        account.matchEntire(value)?.let {
            val productKind = if (kind == EmailKind.REFUND_IN_PROGRESS) {
                ProductKind.ACCOUNT_OR_DEBIT
            } else {
                ProductKind.ACCOUNT
            }
            return EmailProduct(it.groupValues[1], productKind)
        }
        return masked.matchEntire(value)?.let {
            EmailProduct(it.groupValues[1] + it.groupValues[2], ProductKind.MASKED_ACCOUNT)
        }
    }

    private fun minor(value: JsonPrimitive?): Long? {
        if (value == null || value.isString || !amount.matches(value.content)) return null
        return try {
            value.content.toBigDecimal().movePointRight(2).longValueExact().takeIf { it > 0 }
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun alias(value: String?): String? {
        val id = value?.removeSurrounding("<", ">")?.takeIf { it.length <= MAX_ID_LENGTH && messageId.matches(it) }
            ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    private fun JsonObject.text(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.length <= MAX_ID_LENGTH }

    private fun JsonObject.flag(key: String): Boolean? =
        (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

    private const val MAX_ID_LENGTH = 512
}
