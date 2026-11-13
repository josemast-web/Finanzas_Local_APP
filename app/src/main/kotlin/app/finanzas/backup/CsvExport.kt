package app.finanzas.backup

/**
 * Plaintext CSV (F09, SEC-05). Lossy and not a restore format. UTF-8 with BOM, ";" separator,
 * CRLF lines, es-CO decimal comma. Free-text cells starting with = + - @ or a control character
 * are prefixed with an apostrophe so spreadsheets do not evaluate them as formulas.
 */
object CsvExport {
    const val BOM = "\uFEFF"
    private const val SEP = ";"
    private val dangerous = setOf('=', '+', '-', '@', '\t', '\r', '\n')

    data class Row(
        val date: String,
        val type: String,
        val status: String,
        val account: String,
        val category: String,
        val amount: String,
        val note: String,
        val merchant: String = "",
        val tags: String = "",
        val excluded: Boolean = false,
        val splitIndex: Int = 0
    )

    fun build(header: List<String>, rows: List<Row>): String = buildString {
        append(BOM)
        append(header.joinToString(SEP) { quote(neutralize(it)) }).append("\r\n")
        rows.forEach { r ->
            val cells = listOf(
                quote(r.date),
                quote(neutralize(r.type)),
                quote(neutralize(r.status)),
                quote(neutralize(r.account)),
                quote(neutralize(r.category)),
                quote(r.amount),
                quote(neutralize(r.note)),
                quote(neutralize(r.merchant)), quote(neutralize(r.tags)), r.excluded.toString(), r.splitIndex.toString()
            )
            append(cells.joinToString(SEP)).append("\r\n")
        }
    }

    fun neutralize(text: String): String = if (text.isNotEmpty() && text[0] in dangerous) "'$text" else text

    private val needsQuotes = setOf(';', '"', '\n', '\r')

    private fun quote(text: String): String =
        if (text.any { it in needsQuotes }) "\"" + text.replace("\"", "\"\"") + "\"" else text
}
