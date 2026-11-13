package app.finanzas.parser

import java.util.Locale

object MerchantName {
    private const val MAX_LENGTH = 60

    fun normalize(value: String?): String? = value
        ?.replace(Regex("[0-9]{4,}"), "")
        ?.replace(Regex("[\\s\\p{Cc}]+"), " ")
        ?.trim()?.uppercase(Locale.ROOT)?.take(MAX_LENGTH)?.trim()?.ifEmpty { null }
}
