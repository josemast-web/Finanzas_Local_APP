package app.finanzas.domain

import app.finanzas.data.db.TransactionRow
import java.text.Normalizer
import java.util.Locale

/** Public brand labels only. Multiple competing names deliberately fall back to initials. */
enum class PayeeBrand(vararg val labels: String) {
    UBER("UBER"),
    RAPPI("RAPPI"),
    D1("D1"),
    DOLLARCITY("DOLLARCITY", "DOLLAR CITY"),
    TEMU("TEMU"),
    MOVISTAR("MOVISTAR"),
    GASES("GASES DEL CARIBE", "GASES DEL CARIB"),
    APORTES("APORTES EN LINEA"),
    MERCADO_PAGO("MERCADO PAGO", "MERCADOPAGO"),
    BOLD("BOLD"),
    IMUSA("IMUSA"),
    FIDUCIARIA("FIDUCIARIA BANCOLOMBIA"),
    TIGO("TIGO"),
    AIR_E("AIR E"),
    TRIPLE_A("TRIPLE A");

    companion object {
        private val marks = Regex("\\p{M}")
        private val punctuation = Regex("[^A-Z0-9]+")
        private val shortName = Regex("[A-ZÁÉÍÓÚÜÑ]+(?: [A-ZÁÉÍÓÚÜÑ]\\.)+")

        fun identify(name: String?): PayeeBrand? {
            val upper = name?.uppercase(Locale.ROOT) ?: return null
            if (shortName.matches(upper)) return null
            val words = Normalizer.normalize(upper, Normalizer.Form.NFD)
                .replace(marks, "").replace(punctuation, " ").trim()
            val padded = " $words "
            return entries.singleOrNull { brand -> brand.labels.any { " $it " in padded } }
        }

        fun initials(name: String): String = name.split(' ').mapNotNull { it.firstOrNull(Char::isLetterOrDigit) }
            .take(2).joinToString("").uppercase(Locale.ROOT)
    }
}

data class PayeeGroup(val label: String?, val rows: List<TransactionRow>, val total: Long?) {
    val id: String get() = rows.first().tx.id
}

/** Equal display text is a browsing aid. Neither suffixes nor initials establish identity. */
fun payeeGroups(rows: List<TransactionRow>): List<PayeeGroup> = rows.groupBy { it.tx.merchant }
    .map { (label, group) ->
        val total = AccountBalance.total(group.map { it.tx.amountMinor })
        PayeeGroup(label, group, total)
    }.sortedWith(compareBy<PayeeGroup> { it.label == null }.thenByDescending { it.total }.thenBy { it.label })
