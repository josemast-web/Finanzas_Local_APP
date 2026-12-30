package app.finanzas.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import app.finanzas.R
import app.finanzas.domain.CategoryStyle
import app.finanzas.ui.theme.LocalSemanticColors

private val localIcons = mapOf(
    "Restaurant" to R.drawable.ic_cat_food,
    "Car" to R.drawable.ic_cat_car,
    "Bag" to R.drawable.ic_cat_bag,
    "Receipt" to R.drawable.ic_cat_receipt,
    "Health" to R.drawable.ic_cat_health,
    "School" to R.drawable.ic_cat_school,
    "Phone" to R.drawable.ic_cat_phone,
    "Movie" to R.drawable.ic_cat_movie,
    "Flight" to R.drawable.ic_cat_flight,
    "Gift" to R.drawable.ic_cat_gift,
    "Pet" to R.drawable.ic_cat_pet,
    "Money" to R.drawable.ic_cat_money
)

@Composable
fun categoryIcon(key: String): ImageVector = when (key) {
    "Home" -> Icons.Outlined.Home
    "Favorite" -> Icons.Outlined.Favorite
    "Star" -> Icons.Outlined.Star
    "Build" -> Icons.Outlined.Build
    else -> localIcons[key]?.let { ImageVector.vectorResource(it) } ?: Icons.Outlined.ShoppingCart
}

@Composable
fun categoryColor(key: String) = LocalSemanticColors.current.chart[CategoryStyle.colors.indexOf(key).coerceAtLeast(0)]
