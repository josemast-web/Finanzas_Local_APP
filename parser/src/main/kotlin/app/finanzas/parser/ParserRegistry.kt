package app.finanzas.parser

class ParserRegistry(private val parsers: List<BankParser>) {
    init {
        require(parsers.map { it.bankId }.distinct().size == parsers.size) { "DUPLICATE_BANK" }
    }

    fun parse(message: SanitizedMessage): ParseResult = parsers.firstOrNull { it.canHandle(message) }?.parse(message)
        ?: ParseResult.Failure(ParseFailure.UNSUPPORTED_BANK)
}
