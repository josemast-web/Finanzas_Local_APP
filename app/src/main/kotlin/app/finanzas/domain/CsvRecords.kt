package app.finanzas.domain

/** Strict quoted fields, doubled quotes, and LF, CRLF, or CR record separators. */
internal class CsvRecords(private val delimiter: Char) {
    private enum class State { START, PLAIN, QUOTED, CLOSED }

    private val field = StringBuilder()
    private val row = mutableListOf<String>()
    private val records = mutableListOf<List<String>>()
    private var state = State.START
    private var skipLf = false

    fun read(text: String): List<List<String>>? {
        for (char in text) {
            if (skipLf && char == '\n') {
                skipLf = false
                continue
            }
            skipLf = false
            if (!accept(char) || row.size > StatementMapping.MAX_COLUMNS || records.size > MAX_RECORDS) return null
        }
        if (state == State.QUOTED) return null
        if (row.isNotEmpty() || state != State.START) finishRow()
        return records.takeIf { it.size <= MAX_RECORDS }
    }

    private fun accept(char: Char): Boolean = when {
        state == State.QUOTED -> {
            if (char == '"') state = State.CLOSED else field.append(char)
            true
        }
        char == delimiter -> {
            finishField()
            true
        }
        char == '\n' || char == '\r' -> {
            finishRow()
            skipLf = char == '\r'
            true
        }
        char == '"' -> acceptQuote()
        state == State.CLOSED || char == '\u0000' -> false
        else -> {
            field.append(char)
            state = State.PLAIN
            true
        }
    }

    private fun acceptQuote(): Boolean {
        if (state == State.PLAIN) return false
        if (state == State.CLOSED) field.append('"')
        state = State.QUOTED
        return true
    }

    private fun finishField() {
        row.add(field.toString())
        field.clear()
        state = State.START
    }

    private fun finishRow() {
        finishField()
        if (row.any { it.isNotBlank() }) records.add(row.toList())
        row.clear()
    }

    companion object {
        private const val MAX_RECORDS = 10_001
    }
}
