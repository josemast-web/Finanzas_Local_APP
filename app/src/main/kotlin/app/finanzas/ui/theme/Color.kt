package app.finanzas.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Tokens from docs/11 section 3 (scheme CONFIRMED D13, hex PROPOSED). The only place hex values live.
private val LightBackground = Color(0xFFF7F7F9)
private val LightSurface = Color(0xFFFFFFFF)
private val LightOnSurface = Color(0xFF1B1B1F)
private val LightOnSurfaceVariant = Color(0xFF5E5E66)
private val LightOutline = Color(0xFFC7C6CE)
private val LightPrimary = Color(0xFF345D8A)
private val LightOnPrimary = Color(0xFFFFFFFF)
private val LightIncome = Color(0xFF2E6B30)
private val LightExpense = Color(0xFFB3261E)
private val LightPending = Color(0xFF8A5300)
private val LightHeroStart = Color(0xFFE8F0F8)
private val LightChart = listOf(
    LightPrimary,
    Color(0xFF5B3F92),
    Color(0xFF0C7773),
    Color(0xFFB05A20),
    Color(0xFF67717C)
)

private val DarkBackground = Color(0xFF121316)
private val DarkSurface = Color(0xFF1C1D21)
private val DarkOnSurface = Color(0xFFE4E2E6)
private val DarkOnSurfaceVariant = Color(0xFFB9B8C0)
private val DarkOutline = Color(0xFF46464F)
private val DarkPrimary = Color(0xFFA3C8F5)
private val DarkOnPrimary = Color(0xFF0B2A4A)
private val DarkIncome = Color(0xFF8ED18F)
private val DarkExpense = Color(0xFFF2B8B5)
private val DarkPending = Color(0xFFF0BE6E)
private val DarkHeroStart = Color(0xFF26384B)
private val DarkChart = listOf(
    DarkPrimary,
    Color(0xFFC9B5F8),
    Color(0xFF80D1C9),
    Color(0xFFF4B67A),
    Color(0xFFAAB8C5)
)

/** Semantic colors outside the Material scheme. Always paired with a sign, icon or label. */
@Immutable
data class SemanticColors(
    val income: Color,
    val expense: Color,
    val pending: Color,
    val success: Color,
    val heroStart: Color,
    val chart: List<Color>
)

internal val LightSemantic =
    SemanticColors(LightIncome, LightExpense, LightPending, LightIncome, LightHeroStart, LightChart)
internal val DarkSemantic = SemanticColors(DarkIncome, DarkExpense, DarkPending, DarkIncome, DarkHeroStart, DarkChart)

// Container roles are mapped to existing tokens so no dynamic or baseline color leaks in (D13).
internal val LightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightBackground,
    onPrimaryContainer = LightPrimary,
    secondary = LightPrimary,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightBackground,
    onSecondaryContainer = LightOnSurface,
    tertiary = LightPrimary,
    onTertiary = LightOnPrimary,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightBackground,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurface,
    surfaceContainerHighest = LightSurface,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = LightExpense,
    onError = LightOnPrimary,
    errorContainer = LightBackground,
    onErrorContainer = LightExpense
)

internal val DarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkBackground,
    onPrimaryContainer = DarkPrimary,
    secondary = DarkPrimary,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkBackground,
    onSecondaryContainer = DarkOnSurface,
    tertiary = DarkPrimary,
    onTertiary = DarkOnPrimary,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkBackground,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurface,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurface,
    surfaceContainerHighest = DarkSurface,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = DarkExpense,
    onError = DarkOnPrimary,
    errorContainer = DarkBackground,
    onErrorContainer = DarkExpense
)
