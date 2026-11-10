package app.finanzas.capture

import app.finanzas.parser.AmountFormat
import java.util.Locale

/** Capture routes available on the device. */
enum class CaptureRoute { SMS, NOTIFICATION }

/** Bank templates with a validated sanitizer and parser. */
object SupportedBanks {
    const val BANCOLOMBIA = "bancolombia"
    const val NEQUI = "nequi"
    const val NU = "nu"
    val ALL = setOf(BANCOLOMBIA, NEQUI, NU)
}

/**
 * A user-enrolled source. The key is a sender code (SMS) or an app package (notification).
 * [bankId] selects the sanitizer/parser; [amountFormat] is the explicit template format (no guessing).
 */
data class EnrolledSource(
    val route: CaptureRoute,
    val key: String,
    val label: String,
    val bankId: String? = null,
    val amountFormat: AmountFormat? = null
)

/**
 * Pure validation rules for source keys. Enrollment reduces accidental ingestion; it does not
 * authenticate a sender (CLAUDE.md, Source trust).
 */
object SourceRules {
    const val MAX_LABEL_LENGTH = 40
    const val MAX_CANDIDATES = 10
    private const val MAX_PACKAGE_LENGTH = 255

    private val shortCode = Regex("^[0-9]{3,6}$")
    private val alphaSender = Regex("^(?=.*[A-Z])[A-Z0-9]{2,11}$")
    private val manualDigits = Regex("^[0-9]{3,15}$")
    private val packageName = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    /** Removes whitespace and upper-cases letters; returns null for an empty address. */
    fun normalizeSmsSender(raw: String?): String? {
        val key = raw?.filterNot { it.isWhitespace() }?.uppercase(Locale.ROOT).orEmpty()
        return key.ifEmpty { null }
    }

    /**
     * True for short codes and alphanumeric senders. Long digit strings may be personal phone
     * numbers, so discovery mode only counts them and never stores them.
     */
    fun isStorableSmsCandidate(key: String): Boolean = shortCode.matches(key) || alphaSender.matches(key)

    /** Manual enrollment also accepts longer digit codes typed explicitly by the owner. */
    fun isValidManualSmsSender(key: String): Boolean = isStorableSmsCandidate(key) || manualDigits.matches(key)

    fun isValidPackage(key: String): Boolean = key.length <= MAX_PACKAGE_LENGTH && packageName.matches(key)

    fun isValidKey(route: CaptureRoute, key: String): Boolean = when (route) {
        CaptureRoute.SMS -> isValidManualSmsSender(key)
        CaptureRoute.NOTIFICATION -> isValidPackage(key)
    }

    /** Normalizes a key typed by the owner for the given route. */
    fun normalizeKey(route: CaptureRoute, raw: String): String = when (route) {
        CaptureRoute.SMS -> normalizeSmsSender(raw).orEmpty()
        CaptureRoute.NOTIFICATION -> raw.trim()
    }

    /** Trims, removes control characters and returns null when nothing usable remains. */
    fun sanitizeLabel(raw: String): String? {
        val label = raw.filterNot { it.isISOControl() }.trim()
        return if (label.isEmpty() || label.length > MAX_LABEL_LENGTH) null else label
    }
}

/** Tab-separated storage encoding for enrolled sources. Keys and labels cannot contain tabs. */
object SourceCodec {
    private const val SEPARATOR = '\t'
    private const val LEGACY_FIELDS = 3
    private const val FIELD_COUNT = 5
    private const val BANK_INDEX = 3
    private const val FORMAT_INDEX = 4

    fun encode(source: EnrolledSource): String = listOf(
        source.route.name,
        source.key,
        source.label,
        source.bankId.orEmpty(),
        source.amountFormat?.name.orEmpty()
    ).joinToString(SEPARATOR.toString())

    /** Accepts Phase 0 rows (3 fields) and current rows (5 fields). Invalid rows are dropped. */
    fun decode(value: String): EnrolledSource? {
        val parts = value.split(SEPARATOR, limit = FIELD_COUNT)
        val route = parts.takeIf { it.size == LEGACY_FIELDS || it.size == FIELD_COUNT }
            ?.let { p -> CaptureRoute.entries.firstOrNull { it.name == p[0] } }
        val label = parts.getOrNull(2)?.let(SourceRules::sanitizeLabel)
        val bank = parts.getOrNull(BANK_INDEX)?.takeIf { it in SupportedBanks.ALL }
        val format = parts.getOrNull(FORMAT_INDEX)?.let { f -> AmountFormat.entries.firstOrNull { it.name == f } }
        return if (route != null && label != null && SourceRules.isValidKey(route, parts[1])) {
            EnrolledSource(route, parts[1], label, bank, format)
        } else {
            null
        }
    }
}
