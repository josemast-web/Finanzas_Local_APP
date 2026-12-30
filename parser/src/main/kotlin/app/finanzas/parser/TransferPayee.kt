package app.finanzas.parser

import java.util.Locale

/** Input comes exclusively from the named destination slot of an enrolled bank SMS template. */
internal object TransferPayee {
    private const val MAX_WORDS = 7
    private val word = Regex("[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]{1,24}")
    private val reserved = setOf(
        "CUENTA", "CLAVE", "CÓDIGO", "CODIGO", "OTP", "LLAVE", "TOKEN", "CELULAR", "CORREO",
        "NEQUI", "BANCOLOMBIA", "DESCONOCIDO", "NOMBRE", "TELÉFONO", "TELEFONO", "SAS", "LTDA", "NIT"
    )
    private val label = Regex("[A-ZÁÉÍÓÚÜÑ]{2,24}(?: [A-ZÁÉÍÓÚÜÑ]\\.){1,6}")

    fun abbreviate(raw: String?): String? {
        val words = raw?.trim()?.split(" ") ?: return null
        if (words.size !in 2..MAX_WORDS || words.any { !word.matches(it) || it.uppercase(Locale.ROOT) in reserved }) {
            return null
        }
        val result = words.first() + words.drop(1).joinToString("") { " " + it.first() + "." }
        return checked(result.uppercase(Locale.ROOT))
    }

    fun checked(value: String?): String? = value?.takeIf { label.matches(it) }
}
