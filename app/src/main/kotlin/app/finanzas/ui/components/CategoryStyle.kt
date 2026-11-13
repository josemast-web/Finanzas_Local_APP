package app.finanzas.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Star
import androidx.compose.runtime.Composable
import app.finanzas.domain.CategoryStyle
import app.finanzas.ui.theme.LocalSemanticColors

fun categoryIcon(key: String) = when (key) {
    "Home" -> Icons.Outlined.Home
    "Favorite" -> Icons.Outlined.Favorite
    "Star" -> Icons.Outlined.Star
    "Build" -> Icons.Outlined.Build
    else -> Icons.Outlined.ShoppingCart
}

@Composable
fun categoryColor(key: String) = LocalSemanticColors.current.chart[CategoryStyle.colors.indexOf(key).coerceAtLeast(0)]
