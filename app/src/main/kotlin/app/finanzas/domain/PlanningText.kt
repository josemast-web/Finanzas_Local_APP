package app.finanzas.domain

import app.finanzas.parser.MerchantName

private const val MAX_LABEL_INPUT = 256
private val contact = Regex("""\S+@\S+|(?:[a-z][a-z0-9+.-]*://|www\.)\S+""", RegexOption.IGNORE_CASE)
private val nonLetters = Regex("""[^\p{L}\p{M}\s]""")
private val security = Regex("""\b(?:CLAVE|TOKEN|OTP|C[OÓ]DIGO|CONTRASEÑA)\b""")

/** Reduces free text to short normalized labels for planning or in-memory preview. */
internal fun normalizePlanningText(value: String?): String? {
    val bounded = value?.takeIf { it.length <= MAX_LABEL_INPUT } ?: return null
    return MerchantName.normalize(bounded.replace(contact, " ").replace(nonLetters, " "))
        ?.takeUnless(security::containsMatchIn)
}
