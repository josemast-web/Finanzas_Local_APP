package app.finanzas.domain

import app.finanzas.data.db.RuleEntity

/**
 * Owner-requested starter rules (2026-12-09): merchant keywords seen in the owner's last five
 * months of SMS plus common Colombian merchants. They run after the owner's own rules, only set
 * a category, and never replace a category the owner chose. Transfers to people carry no
 * merchant and are left for manual review.
 */
object DefaultCategoryRules {
    data class Starter(val id: String, val name: String, val categoryId: String, val keywords: List<String>)

    val starters = listOf(
        Starter(
            "default-transport",
            "Transporte (comercios)",
            "cat-transport",
            listOf("UBER", "DIDI", "CABIFY", "INDRIVE", "TRANSMETRO", "TERPEL", "PRIMAX", "BIOMAX", "PEAJE")
        ),
        Starter(
            "default-food",
            "Alimentación (comercios)",
            "cat-food",
            listOf(
                "RAPPI", "IFOOD", "TIENDA D1", "OXXO", "EXITO", "OLIMPICA", "CARULLA", "JUMBO",
                "SUPERMERCADO", "PANADERIA", "RESTAURA"
            )
        ),
        Starter(
            "default-utilities",
            "Servicios públicos (comercios)",
            "cat-utilities",
            listOf(
                "GASES DEL CARIB",
                "MOVISTAR",
                "COMCEL",
                "TIGO UNE",
                "AIR-E",
                "TRIPLE A",
                "FIDUCIARIA BANCOLOMBIA",
                "FIDEICOMISOS SOCIEDAD FIDUCIAR"
            )
        ),
        Starter(
            "default-health",
            "Salud (comercios)",
            "cat-health",
            listOf("APORTES EN LINEA", "DROGUERIA", "FARMACIA", "CRUZ VERDE", "FARMATODO", "LA REBAJA")
        ),
        Starter(
            "default-shopping",
            "Compras (comercios)",
            "cat-shopping",
            listOf(
                "DOLLARCITY", "NOVAVENTA", "FALABELLA", "MERCADOLIBRE", "MERCADO LIBRE", "AMAZON", "TEMU",
                "SHEIN", "ALKOSTO", "HOMECENTER", "IMUSA"
            )
        ),
        Starter(
            "default-leisure",
            "Entretenimiento (comercios)",
            "cat-leisure",
            listOf("NETFLIX", "SPOTIFY", "DISNEY", "CINEMARK", "PROCINAL", "CINE COLOMBIA", "STEAM", "YOUTUBE", "HBO")
        )
    )

    /** After any owner rule, which keeps priorities from zero upwards. */
    const val FIRST_PRIORITY = 1_000

    fun entities(nowMs: Long): List<RuleEntity> = starters.mapIndexed { index, s ->
        RuleEntity(
            id = s.id,
            name = s.name,
            enabled = true,
            priority = FIRST_PRIORITY + index,
            matchMode = MatchMode.ANY.name,
            conditionsJson = RuleJson.encode(
                s.keywords.map { RuleCondition(RuleField.MERCHANT, RuleOperator.CONTAINS, it) }
            ),
            actionsJson = RuleJson.encode(RuleActions(categoryId = s.categoryId)),
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
    }
}
