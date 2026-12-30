package app.finanzas.ui.components

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import app.finanzas.R

/** Says what to fix. The code is shown only when there is no specific message (docs/13). */
fun Resources.errorText(code: String): String =
    specificError(code)?.let(::getString) ?: getString(R.string.error_save, code)

@Composable
fun errorText(code: String): String = LocalResources.current.errorText(code)

@StringRes
@Suppress("CyclomaticComplexMethod")
private fun specificError(code: String): Int? = when (code) {
    "AMOUNT" -> R.string.error_amount
    "NOTE" -> R.string.error_note
    "TYPE" -> R.string.error_type
    "ACCOUNT_REQUIRED" -> R.string.error_account_required
    "TRANSFER_ACCOUNTS" -> R.string.error_to_account
    "TRANSFER_PAIR_REQUIRED" -> R.string.confirm_needs_transfer_pair
    "TRANSFER_LEG" -> R.string.error_transfer_leg
    "NOT_FOUND" -> R.string.error_not_found
    "NOT_PENDING" -> R.string.error_not_pending
    "UNDO_STALE" -> R.string.error_undo_stale
    "NAME" -> R.string.error_category_name
    "CATEGORY", "CATEGORY_TREE" -> R.string.error_category
    "TAG_NAME" -> R.string.error_tag_name
    "SPLIT_TRANSFER" -> R.string.error_split_transfer
    "TAG" -> R.string.error_tag
    "SPLIT_SUM", "SPLIT_LINE", "SPLIT_ORDER", "SPLIT_OVERFLOW" -> R.string.split_invalid
    "LABEL" -> R.string.error_label
    "LAST4" -> R.string.error_last4
    "CARD_LAST4" -> R.string.error_debit_cards
    "OPENING" -> R.string.error_opening
    "NU_POSITIONS" -> R.string.nu_change_bank
    else -> null
}
