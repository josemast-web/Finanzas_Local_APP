package app.finanzas.ui.components

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color

/** One month total: a labelled, already formatted amount. */
data class FlowValue(@param:StringRes val label: Int, val value: String, val color: Color)
