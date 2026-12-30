package app.finanzas.ui.components

import androidx.annotation.StringRes
import app.finanzas.R
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.PendingReason
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType

/** Maps stored codes to Spanish labels (D14). Codes themselves never appear in the UI alone. */
object Labels {
    @StringRes
    fun type(type: TxType): Int = when (type) {
        TxType.EXPENSE -> R.string.type_expense
        TxType.INCOME -> R.string.type_income
        TxType.TRANSFER_OUT -> R.string.type_transfer_out
        TxType.TRANSFER_IN -> R.string.type_transfer_in
        TxType.REFUND -> R.string.type_refund
        TxType.ADJUSTMENT -> R.string.type_adjustment
    }

    @StringRes
    fun source(source: CaptureSource): Int = when (source) {
        CaptureSource.SMS -> R.string.sources_route_sms
        CaptureSource.NOTIFICATION -> R.string.sources_route_notification
        CaptureSource.EMAIL -> R.string.source_email
    }

    @StringRes
    fun reason(reason: PendingReason): Int = when (reason) {
        PendingReason.UNKNOWN_SOURCE -> R.string.reason_unknown_source
        PendingReason.PARSE_FAILURE -> R.string.reason_parse_failure
        PendingReason.UNRESOLVED_ACCOUNT -> R.string.reason_unresolved_account
        PendingReason.POSSIBLE_DUPLICATE -> R.string.reason_possible_duplicate
        PendingReason.NEEDS_CLASSIFICATION -> R.string.reason_needs_classification
        PendingReason.REDACTED -> R.string.reason_redacted
        PendingReason.METADATA_ONLY -> R.string.reason_metadata_only
        PendingReason.IMPORTED_REVIEW -> R.string.reason_imported_review
        PendingReason.INCOME_REVIEW -> R.string.reason_income_review
        PendingReason.INCOME_AMOUNT_MISSING -> R.string.reason_income_amount_missing
    }

    @StringRes
    fun status(status: LedgerStatus): Int = when (status) {
        LedgerStatus.CONFIRMED -> R.string.status_confirmed
        LedgerStatus.PENDING -> R.string.status_pending
        LedgerStatus.IGNORED -> R.string.status_ignored
        LedgerStatus.DELETED -> R.string.status_deleted
    }

    @StringRes
    fun accountType(type: AccountType): Int = when (type) {
        AccountType.SAVINGS -> R.string.acct_savings
        AccountType.CHECKING -> R.string.acct_checking
        AccountType.CREDIT_CARD -> R.string.acct_credit_card
        AccountType.CASH -> R.string.acct_cash
        AccountType.WALLET -> R.string.acct_wallet
        AccountType.OTHER -> R.string.acct_other
    }

    @StringRes
    fun categoryKind(kind: CategoryKind): Int = when (kind) {
        CategoryKind.EXPENSE -> R.string.category_kind_expense
        CategoryKind.INCOME -> R.string.category_kind_income
        CategoryKind.ANY -> R.string.category_kind_any
    }
}
