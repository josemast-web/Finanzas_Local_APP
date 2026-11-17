package app.finanzas.domain

import app.finanzas.parser.AmountFormat
import app.finanzas.parser.AmountNormalizer
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

enum class StatementDate(val pattern: String) {
    ISO("uuuu-MM-dd"),
    DMY("dd/MM/uuuu"),
    MDY("MM/dd/uuuu");

    val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
}

enum class StatementDirection { POSITIVE_CREDIT, POSITIVE_DEBIT, DEBIT_CREDIT }

data class StatementMapping(
    val dateColumn: Int,
    val descriptionColumn: Int,
    val amountColumn: Int,
    val creditColumn: Int?,
    val dateFormat: StatementDate,
    val amountFormat: AmountFormat,
    val direction: StatementDirection
) {
    fun encode(): String = listOf(
        dateColumn,
        descriptionColumn,
        amountColumn,
        creditColumn ?: "",
        dateFormat.name,
        amountFormat.name,
        direction.name
    ).joinToString("|")

    fun valid(width: Int): Boolean {
        val columns = listOfNotNull(dateColumn, descriptionColumn, amountColumn, creditColumn)
        return (direction == StatementDirection.DEBIT_CREDIT) == (creditColumn != null) &&
            columns.distinct().size == columns.size &&
            columns.all { it in 0 until width } &&
            amountFormat != AmountFormat.AUTO_STRICT
    }

    companion object {
        const val MAX_COLUMNS = 100

        private const val MAPPING_FIELDS = 7
        private const val COLUMN_FIELDS = 4

        fun decode(raw: String): StatementMapping? {
            val parts = raw.split('|')
            if (parts.size != MAPPING_FIELDS) return null
            val (date, description, amount) = parts.take(COLUMN_FIELDS).map(String::toIntOrNull)
            val credit = parts[COLUMN_FIELDS - 1].toIntOrNull()
            val (dateName, amountName, directionName) = parts.drop(COLUMN_FIELDS)
            val dateFormat = StatementDate.entries.firstOrNull { it.name == dateName }
            val amountFormat = AmountFormat.entries.firstOrNull { it.name == amountName }
            val direction = StatementDirection.entries.firstOrNull { it.name == directionName }
            if (date == null || description == null || amount == null) return null
            return if (dateFormat == null || amountFormat == null || direction == null) {
                null
            } else {
                StatementMapping(date, description, amount, credit, dateFormat, amountFormat, direction)
                    .takeIf { it.valid(MAX_COLUMNS) && it.encode() == raw }
            }
        }
    }
}

class StatementFile(
    val sha256: String,
    val delimiter: Char,
    val headers: List<String?>,
    internal val rows: List<List<String>>
) {
    val width: Int get() = headers.size
}

data class StatementLine(
    val row: Int,
    val date: LocalDate,
    val amountMinor: Long,
    val debit: Boolean,
    val description: String? = null
)

sealed interface StatementParse {
    data class Ok(val lines: List<StatementLine>) : StatementParse

    data class InvalidRow(val row: Int) : StatementParse

    data object InvalidMapping : StatementParse
}

object StatementCsv {
    const val MAX_BYTES = 2 * 1024 * 1024
    const val MAX_YEAR = 9999
    private const val MIN_COLUMNS = 3
    private val delimiters = listOf(',', ';', '\t')

    fun read(bytes: ByteArray): StatementFile? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        val text = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        } catch (_: CharacterCodingException) {
            return null
        }
        val candidate = delimiters.mapNotNull { delimiter ->
            val rows = CsvRecords(delimiter).read(text) ?: return@mapNotNull null
            val width = rows.firstOrNull()?.size ?: return@mapNotNull null
            if (rows.size < 2 || width < MIN_COLUMNS || rows.any { it.size != width }) return@mapNotNull null
            StatementFile(sha256(bytes), delimiter, rows.first().map(::normalizePlanningText), rows.drop(1))
        }
        return candidate.singleOrNull()
    }

    fun parse(file: StatementFile, mapping: StatementMapping): StatementParse {
        if (!mapping.valid(file.width)) return StatementParse.InvalidMapping
        val lines = file.rows.mapIndexed { index, row ->
            val number = index + 2
            parseLine(row, mapping, number) ?: return StatementParse.InvalidRow(number)
        }
        return StatementParse.Ok(lines)
    }

    private fun parseLine(fields: List<String>, mapping: StatementMapping, row: Int): StatementLine? {
        val date = try {
            LocalDate.parse(fields[mapping.dateColumn].trim(), mapping.dateFormat.formatter)
        } catch (_: DateTimeParseException) {
            return null
        }
        if (date.year !in 1..MAX_YEAR) return null
        val amount = fields[mapping.amountColumn].trim()
        val creditColumn = mapping.creditColumn
        val parsed = if (creditColumn == null) {
            signed(row, date, amount, mapping)
        } else {
            separated(row, date, amount, fields[creditColumn].trim(), mapping.amountFormat)
        }
        return parsed?.copy(description = normalizePlanningText(fields[mapping.descriptionColumn]))
    }

    private fun signed(row: Int, date: LocalDate, text: String, mapping: StatementMapping): StatementLine? {
        val negative = text.startsWith('-')
        val unsigned = text.removePrefix("-").let { if (negative) it else it.removePrefix("+") }
        val amount = minor(unsigned, mapping.amountFormat)?.takeIf { it > 0 } ?: return null
        val debit = negative == (mapping.direction == StatementDirection.POSITIVE_CREDIT)
        return StatementLine(row, date, amount, debit)
    }

    private fun separated(
        row: Int,
        date: LocalDate,
        debit: String,
        credit: String,
        format: AmountFormat
    ): StatementLine? {
        val out = minor(debit, format) ?: return null
        val incoming = minor(credit, format) ?: return null
        if ((out > 0) == (incoming > 0)) return null
        return StatementLine(row, date, maxOf(out, incoming), out > 0)
    }

    private fun minor(value: String, format: AmountFormat): Long? = when {
        value.isEmpty() -> 0L
        value.startsWith('$') || value.startsWith("COP") -> AmountNormalizer.toMinorUnits(value, format)
        else -> AmountNormalizer.toMinorUnits("\$$value", format)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }
}
