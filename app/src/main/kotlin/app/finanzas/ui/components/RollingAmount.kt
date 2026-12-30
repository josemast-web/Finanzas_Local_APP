package app.finanzas.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle

/**
 * Amount whose digits roll to a new value. TalkBack always gets the final text at once. The system
 * "remove animations" setting makes the change immediate, because Compose follows its duration scale.
 */
@Composable
fun RollingAmount(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current
) {
    val figures = style.copy(fontFeatureSettings = "tnum")
    // A row of digits cannot wrap, so large text keeps the plain version that never clips.
    if (LocalDensity.current.fontScale > ROLL_SCALE) {
        Text(text, modifier, color = color, style = figures)
        return
    }
    Row(modifier.clipToBounds().clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { index, char ->
            // Counted from the right, so units stay units when the amount grows.
            val place = text.length - index
            key(place) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        val spec = ROLL_MS to place * STAGGER_MS
                        val up = if (targetState > initialState) 1 else -1
                        (
                            slideInVertically(tween(spec.first, spec.second)) { it * up } +
                                fadeIn(tween(spec.first, spec.second))
                            ) togetherWith (
                            slideOutVertically(tween(spec.first, spec.second)) { -it * up } +
                                fadeOut(tween(spec.first, spec.second))
                            )
                    },
                    label = "digit"
                ) { Text(it.toString(), color = color, style = figures, maxLines = 1) }
            }
        }
    }
}

private const val ROLL_SCALE = 1.25f
private const val ROLL_MS = 260
private const val STAGGER_MS = 20
