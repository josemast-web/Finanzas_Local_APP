package app.finanzas.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.finanzas.R

/** Maps SMS-history result codes to owner-facing guidance; unknown codes keep the generic text. */
@Composable
fun historyErrorText(code: String): String = when (code) {
    "NO_SMS_SOURCES" -> stringResource(R.string.history_no_sources)
    "READ_SMS_DENIED" -> stringResource(R.string.history_read_denied)
    "TOO_MANY_SMS" -> stringResource(R.string.history_too_many)
    "PREVIEW_STALE" -> stringResource(R.string.history_stale)
    else -> stringResource(R.string.history_error, code)
}
