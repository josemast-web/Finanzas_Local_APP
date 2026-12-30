package app.finanzas.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

/** Swipe confirmation is immediate and offers undo; ignoring requires a second, explicit tap. */
@Composable
fun SwipeGestureRow(
    canConfirm: Boolean,
    canIgnore: Boolean,
    onConfirm: () -> Unit,
    onIgnore: () -> Unit,
    message: Boolean = false,
    content: @Composable () -> Unit
) {
    if (!canConfirm && !canIgnore) {
        content()
        return
    }
    var askIgnore by remember { mutableStateOf(false) }
    val state = rememberSwipeToDismissBoxState()
    val settled = state.settledValue
    LaunchedEffect(settled) {
        when (settled) {
            SwipeToDismissBoxValue.StartToEnd -> if (canConfirm) onConfirm()
            SwipeToDismissBoxValue.EndToStart -> if (canIgnore) askIgnore = true
            SwipeToDismissBoxValue.Settled -> Unit
        }
        if (settled != SwipeToDismissBoxValue.Settled) state.snapTo(SwipeToDismissBoxValue.Settled)
    }
    val semantic = LocalSemanticColors.current
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = canConfirm,
        enableDismissFromEndToStart = canIgnore,
        backgroundContent = {
            // At rest nothing is drawn, or the tint would show around rounded content.
            if (state.dismissDirection == SwipeToDismissBoxValue.Settled) return@SwipeToDismissBox
            val confirming = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val tint = if (confirming) semantic.income else semantic.expense
            Row(
                Modifier.fillMaxSize().background(
                    tint.copy(alpha = 0.14f)
                ).padding(horizontal = LocalSpacing.current.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (confirming) Arrangement.Start else Arrangement.End
            ) {
                Icon(
                    if (confirming) Icons.Outlined.Check else Icons.Outlined.Close,
                    contentDescription = null,
                    tint = tint
                )
                Text(
                    stringResource(if (confirming) R.string.confirm else R.string.ignore),
                    style = MaterialTheme.typography.labelLarge,
                    color = tint
                )
            }
        }
    ) { content() }
    if (askIgnore) {
        IgnoreConfirmDialog(onDismiss = { askIgnore = false }, messages = if (message) 1 else 0) {
            askIgnore = false
            onIgnore()
        }
    }
}

/** [messages]: 0 for a movement, otherwise how many unrecognized messages are ignored. */
@Composable
fun IgnoreConfirmDialog(onDismiss: () -> Unit, messages: Int = 0, onIgnore: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (messages) {
                    0 -> stringResource(R.string.discard_ignore_title)
                    1 -> stringResource(R.string.discard_raw_title)
                    else -> pluralStringResource(R.plurals.discard_raw_many, messages, messages)
                }
            )
        },
        text = {
            Text(stringResource(if (messages == 0) R.string.discard_ignore_body else R.string.discard_raw_body))
        },
        confirmButton = {
            TextButton(onClick = onIgnore) { Text(stringResource(R.string.ignore)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
