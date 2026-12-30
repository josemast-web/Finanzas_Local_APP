package app.finanzas.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import app.finanzas.R
import app.finanzas.data.db.TransactionEntity
import app.finanzas.domain.PayeeBrand
import app.finanzas.parser.TxType
import app.finanzas.ui.theme.LocalSpacing

private val brandImages = mapOf(
    PayeeBrand.UBER to R.drawable.brand_uber,
    PayeeBrand.RAPPI to R.drawable.brand_rappi,
    PayeeBrand.D1 to R.drawable.brand_d1,
    PayeeBrand.DOLLARCITY to R.drawable.brand_dollarcity,
    PayeeBrand.TEMU to R.drawable.brand_temu,
    PayeeBrand.MOVISTAR to R.drawable.brand_movistar,
    PayeeBrand.GASES to R.drawable.brand_gases,
    PayeeBrand.APORTES to R.drawable.brand_aportes,
    PayeeBrand.MERCADO_PAGO to R.drawable.brand_mercadopago,
    PayeeBrand.BOLD to R.drawable.brand_bold,
    PayeeBrand.IMUSA to R.drawable.brand_imusa,
    PayeeBrand.FIDUCIARIA to R.drawable.brand_bancolombia,
    PayeeBrand.TIGO to R.drawable.brand_tigo,
    PayeeBrand.AIR_E to R.drawable.brand_aire,
    PayeeBrand.TRIPLE_A to R.drawable.brand_triplea
)

/** Local brand mark, or null when the name matches none or several. */
fun brandImage(name: String?): Int? = PayeeBrand.identify(name)?.let(brandImages::get)

@Composable
fun payeeTitle(tx: TransactionEntity): String? {
    val suffix = tx.counterpartyLast4
    return tx.merchant ?: if (tx.type == TxType.EXPENSE && suffix != null) {
        stringResource(R.string.payee_suffix, suffix)
    } else {
        null
    }
}

@Composable
fun PayeeBadge(name: String?, type: TxType = TxType.EXPENSE) {
    val brand = remember(name) { PayeeBrand.identify(name) }
    val initials = remember(name) { name?.let(PayeeBrand::initials).orEmpty() }
    if (type != TxType.EXPENSE || name.isNullOrBlank() || initials.isEmpty()) {
        Box(
            Modifier.size(LocalSpacing.current.xxl + LocalSpacing.current.s)
                .background(typeColor(type).copy(alpha = TILE_ALPHA), CircleShape),
            contentAlignment = Alignment.Center
        ) { TypeIcon(type) }
        return
    }
    val spacing = LocalSpacing.current
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (brand == null) colors.primaryContainer else colorResource(R.color.launcher_foreground),
        modifier = Modifier.size(spacing.xxl + spacing.s).clearAndSetSemantics { }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (brand != null) {
                Image(
                    painterResource(brandImages.getValue(brand)),
                    contentDescription = null,
                    modifier = Modifier.size(spacing.xxl + spacing.s).padding(spacing.xs)
                )
            } else {
                Text(
                    initials,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
