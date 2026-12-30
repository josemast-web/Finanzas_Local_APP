package app.finanzas.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import app.finanzas.R

/**
 * Unsaved form input. It survives locking and rotation in process memory only, so amounts,
 * names and notes never reach the saved-state Bundle (SEC-04). Process death drops it.
 */
class FormMemory {
    private val values = mutableMapOf<String, Map<String, List<Any?>>>()

    fun read(key: String): Map<String, List<Any?>>? = values[key]

    fun write(key: String, saved: Map<String, List<Any?>>) {
        values[key] = saved
    }

    fun clear() = values.clear()
}

/** Redirects rememberSaveable inside [content] to [memory]. */
@Composable
fun KeepInMemory(formKey: String, memory: FormMemory, content: @Composable () -> Unit) {
    key(formKey) {
        val registry = remember { SaveableStateRegistry(memory.read(formKey)) { true } }
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry, content = content)
        // Registered last, so it is disposed first, while the content is still registered.
        DisposableEffect(Unit) {
            onDispose { memory.write(formKey, registry.performSave()) }
        }
    }
}

/** True while the visible form has input that leaving would lose. */
val LocalUnsavedChanges = staticCompositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

@Composable
fun TrackUnsavedChanges(dirty: Boolean) {
    val holder = LocalUnsavedChanges.current
    SideEffect { holder.value = dirty }
    DisposableEffect(holder) { onDispose { holder.value = false } }
}

@Composable
fun DiscardChangesDialog(onKeep: () -> Unit, onDiscard: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.unsaved_title)) },
        text = { Text(stringResource(R.string.unsaved_body)) },
        confirmButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.unsaved_discard)) } },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.unsaved_keep)) } }
    )
}
