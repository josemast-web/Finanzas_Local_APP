package app.finanzas.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.finanzas.ui.components.PENDING_TINT
import app.finanzas.ui.components.TILE_ALPHA
import app.finanzas.ui.theme.DarkScheme
import app.finanzas.ui.theme.DarkSemantic
import app.finanzas.ui.theme.LightScheme
import app.finanzas.ui.theme.LightSemantic
import app.finanzas.ui.theme.SemanticColors
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** docs/11 section 15: text tokens reach 4.5:1 and control borders 3:1 on their surfaces. */
class ThemeContrastTest {
    @Test
    fun lightPalette() = check(LightScheme, LightSemantic)

    @Test
    fun darkPalette() = check(DarkScheme, DarkSemantic)

    private fun check(scheme: ColorScheme, semantic: SemanticColors) {
        val text = listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary) +
            listOf(semantic.income, semantic.expense, semantic.pending, semantic.transfer)
        listOf(scheme.background, scheme.surface, scheme.secondaryContainer).forEach { surface ->
            text.forEach { assertTrue(ratio(it, surface) >= 4.5f, "$it on $surface") }
        }
        listOf(scheme.background, scheme.surface).forEach {
            assertTrue(ratio(scheme.outline, it) >= 3f, "outline on $it")
        }
        assertTrue(ratio(scheme.onPrimary, scheme.primary) >= 4.5f)
        val pendingRow = semantic.pending.copy(alpha = PENDING_TINT).compositeOver(scheme.surface)
        listOf(scheme.onSurface, scheme.onSurfaceVariant, semantic.pending).forEach {
            assertTrue(ratio(it, pendingRow) >= 4.5f, "$it on a pending row")
        }
        (semantic.chart + listOf(scheme.primary, semantic.income, semantic.expense, semantic.transfer)).forEach {
            val tile = it.copy(alpha = TILE_ALPHA).compositeOver(scheme.surface)
            assertTrue(ratio(it, tile) >= 3f, "$it on its icon tile")
        }
        // Transfers are neither income nor a primary action.
        assertNotEquals(scheme.primary, semantic.transfer)
    }

    private fun ratio(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }
}
