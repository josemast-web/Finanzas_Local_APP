package app.finanzas.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.finanzas.R
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TimeBasis
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.parser.TxType
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.YearMonth

/** Semantic color for a movement type; always paired with sign and icon (docs/11 section 15). */
@Composable
fun typeColor(type: TxType): Color = when (type) {
    TxType.INCOME, TxType.REFUND -> LocalSemanticColors.current.income
    TxType.EXPENSE -> LocalSemanticColors.current.expense
    TxType.TRANSFER_OUT, TxType.TRANSFER_IN -> LocalSemanticColors.current.transfer
    TxType.ADJUSTMENT -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Opaque, so the swipe background never shows through a row at rest. */
@Composable
fun pendingContainer(): Color =
    LocalSemanticColors.current.pending.copy(alpha = PENDING_TINT).compositeOver(MaterialTheme.colorScheme.surface)

@Composable
fun TypeIcon(type: TxType) {
    val tint = typeColor(type)
    when (type) {
        TxType.INCOME -> Icon(Icons.Outlined.AddCircle, contentDescription = null, tint = tint)
        TxType.EXPENSE -> Icon(Icons.Outlined.ShoppingCart, contentDescription = null, tint = tint)
        TxType.REFUND -> Icon(Icons.Outlined.Refresh, contentDescription = null, tint = tint)
        TxType.ADJUSTMENT -> Icon(Icons.Outlined.Edit, contentDescription = null, tint = tint)
        TxType.TRANSFER_OUT, TxType.TRANSFER_IN ->
            Icon(painterResource(R.drawable.ic_swap), contentDescription = null, tint = tint)
    }
}

/** Signed amount with tabular figures; pending amounts use the pending token (docs/11 section 5). */
@Composable
fun AmountText(type: TxType, minor: Long, pending: Boolean, style: TextStyle = MaterialTheme.typography.titleMedium) {
    val color = if (pending) LocalSemanticColors.current.pending else typeColor(type)
    Text(
        text = Money.signed(type, minor),
        style = style.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
        color = color
    )
}

/**
 * One movement row. [selected] non-null shows a checkbox (selection mode); [onLongClick]
 * starts selection.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionRowItem(
    row: TransactionRow,
    selected: Boolean? = null,
    onLongClick: (() -> Unit)? = null,
    showDate: Boolean = true,
    onClick: () -> Unit
) {
    val tx = row.tx
    val pending = tx.status == LedgerStatus.PENDING
    val local = LedgerTime.fromStorage(tx.occurredAt)
    val time = if (showDate) LedgerTime.display(local) else LedgerTime.displayTime(local)
    val approx = if (tx.timeBasis ==
        TimeBasis.SOURCE_FALLBACK
    ) {
        " (" + stringResource(R.string.approx_time) + ")"
    } else {
        ""
    }
    val typeLabel = stringResource(Labels.type(tx.type))
    val title = payeeTitle(tx) ?: row.categoryName ?: tx.note?.takeIf { it.isNotBlank() } ?: typeLabel
    val category = when {
        tx.type !in CATEGORIZED -> null
        row.categoryName == null -> stringResource(R.string.no_category)
        else -> row.categoryName.takeIf { it != title }
    }
    val account = row.accountLabel ?: stringResource(R.string.no_account)
    val unconfirmed = stringResource(R.string.badge_unconfirmed)
    val spoken = typeLabel + ", " + Money.spoken(tx.amountMinor) + (if (pending) ", $unconfirmed" else "")
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalSpacing.current.minRowHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = if (selected == true) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            ListItemDefaults.colors(
                containerColor = if (pending) {
                    pendingContainer()
                } else {
                    MaterialTheme.colorScheme.surface
                }
            )
        },
        leadingContent = {
            if (selected !=
                null
            ) {
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                PayeeBadge(tx.merchant, tx.type)
            }
        },
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                listOfNotNull(
                    category,
                    "$time$approx",
                    account,
                    unconfirmed.takeIf { pending },
                    stringResource(R.string.excluded_badge).takeIf { tx.excludeFromReports }
                ).joinToString(" · ")
            )
        },
        trailingContent = {
            Row(
                modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.xs)
            ) {
                if (pending) {
                    Icon(
                        Icons.Outlined.Warning,
                        contentDescription = null,
                        tint = LocalSemanticColors.current.pending
                    )
                }
                AmountText(tx.type, tx.amountMinor, pending)
            }
        }
    )
}

internal const val PENDING_TINT = 0.10f
private val CATEGORIZED = setOf(TxType.EXPENSE, TxType.INCOME, TxType.REFUND)

@Composable
fun MonthHeader(month: YearMonth, onShift: (Long) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(horizontal = LocalSpacing.current.xs), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShift(-1) }) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_prev_month)
                )
            }
            Text(
                LedgerTime.displayMonth(month),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onShift(1) }) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next_month)
                )
            }
        }
    }
}

/** Simple single-choice dialog; avoids experimental dropdown APIs. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    label: @Composable (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                items(options) { option ->
                    ListItem(
                        headlineContent = { Text(label(option)) },
                        modifier = Modifier
                            .heightIn(min = LocalSpacing.current.minRowHeight)
                            .clickable { onPick(option) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
