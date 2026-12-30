package app.finanzas.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Tokens from docs/11 section 3 (scheme CONFIRMED D13, hex PROPOSED). The only place hex values live.
private val LightBackground = Color(0xFFEDF0EB)
private val LightSurface = Color(0xFFFFFFFF)
private val LightOnSurface = Color(0xFF1B1D1B)
private val LightOnSurfaceVariant = Color(0xFF555B56)
private val LightOutline = Color(0xFF7C847E)
private val LightOutlineVariant = Color(0xFFC6CCC6)
private val LightContainer = Color(0xFFD6E5DD)
private val LightPrimary = Color(0xFF126635)
private val LightOnPrimary = Color(0xFFFFFFFF)
private val LightIncome = Color(0xFF2E6B30)
private val LightExpense = Color(0xFFB3261E)
private val LightPending = Color(0xFF8A5300)
private val LightTransfer = Color(0xFF345D8A)
private val LightHeroStart = Color(0xFFE3EEE7)
private val LightChart = listOf(
    LightTransfer,
    Color(0xFF5B3F92),
    Color(0xFF0C7773),
    Color(0xFFB05A20),
    Color(0xFF67717C)
)

private val DarkBackground = Color(0xFF101411)
private val DarkSurface = Color(0xFF1A1F1B)
private val DarkOnSurface = Color(0xFFE2E5E1)
private val DarkOnSurfaceVariant = Color(0xFFB5BCB6)
private val DarkOutline = Color(0xFF757E77)
private val DarkOutlineVariant = Color(0xFF424A44)
private val DarkContainer = Color(0xFF274333)
private val DarkPrimary = Color(0xFF8FD6A6)
private val DarkOnPrimary = Color(0xFF08301A)
private val DarkIncome = Color(0xFF8ED18F)
private val DarkExpense = Color(0xFFF2B8B5)
private val DarkPending = Color(0xFFF0BE6E)
private val DarkTransfer = Color(0xFFA3C8F5)
private val DarkHeroStart = Color(0xFF22382B)
private val DarkChart = listOf(
    DarkTransfer,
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
    val transfer: Color,
    val heroStart: Color,
    val chart: List<Color>
)

internal val LightSemantic =
    SemanticColors(LightIncome, LightExpense, LightPending, LightIncome, LightTransfer, LightHeroStart, LightChart)
internal val DarkSemantic =
    SemanticColors(DarkIncome, DarkExpense, DarkPending, DarkIncome, DarkTransfer, DarkHeroStart, DarkChart)

// Container roles are mapped to existing tokens so no dynamic or baseline color leaks in (D13).
internal val LightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    inversePrimary = DarkPrimary,
    primaryContainer = LightContainer,
    onPrimaryContainer = LightPrimary,
    secondary = LightPrimary,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightContainer,
    onSecondaryContainer = LightOnSurface,
    tertiary = LightPrimary,
    onTertiary = LightOnPrimary,
    tertiaryContainer = LightContainer,
    onTertiaryContainer = LightOnSurface,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceTint = LightPrimary,
    inverseSurface = LightOnSurface,
    inverseOnSurface = LightBackground,
    surfaceBright = LightSurface,
    surfaceDim = LightBackground,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurface,
    surfaceContainerHighest = LightSurface,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightExpense,
    onError = LightOnPrimary,
    errorContainer = LightBackground,
    onErrorContainer = LightExpense
)

internal val DarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    inversePrimary = LightPrimary,
    primaryContainer = DarkContainer,
    onPrimaryContainer = DarkPrimary,
    secondary = DarkPrimary,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkContainer,
    onSecondaryContainer = DarkOnSurface,
    tertiary = DarkPrimary,
    onTertiary = DarkOnPrimary,
    tertiaryContainer = DarkContainer,
    onTertiaryContainer = DarkOnSurface,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceTint = DarkPrimary,
    inverseSurface = DarkOnSurface,
    inverseOnSurface = DarkBackground,
    surfaceBright = DarkSurface,
    surfaceDim = DarkBackground,
    surfaceContainerLowest = DarkSurface,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurface,
    surfaceContainerHighest = DarkSurface,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkExpense,
    onError = DarkOnPrimary,
    errorContainer = DarkBackground,
    onErrorContainer = DarkExpense
)
