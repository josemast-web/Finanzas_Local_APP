package app.finanzas.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import app.finanzas.R
import app.finanzas.capture.FixtureExport
import app.finanzas.capture.FixtureWriteResult
import app.finanzas.parser.FixtureBody
import app.finanzas.parser.MessageMasker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** All drafts and approved text are memory-only; activity recreation cancels the export safely. */
@Composable
fun FixtureExportButton(maskedText: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<FixtureBody?>(null) }
    var approved by remember { mutableStateOf<FixtureBody?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FixtureWriteResult?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val body = approved
            approved = null
            if (uri != null && body != null) {
                busy = true
                scope.launch {
                    result = withContext(Dispatchers.IO) {
                        FixtureExport.write(body) { context.contentResolver.openOutputStream(uri, "wt") }
                    }
                    busy = false
                }
            } else if (uri != null) {
                result = FixtureWriteResult.FAILED
            }
        }
    TextButton(onClick = {
        result = null
        preview = MessageMasker.maskForFixture(maskedText)
        if (preview == null) result = FixtureWriteResult.FAILED
    }, enabled = !busy && approved == null) { Text(stringResource(R.string.fixture_export)) }
    result?.let {
        Text(
            stringResource(
                if (it ==
                    FixtureWriteResult.SAVED
                ) {
                    R.string.fixture_saved
                } else {
                    R.string.fixture_failed
                }
            )
        )
    }
    preview?.let { initial ->
        FixturePreview(initial, onDismiss = { preview = null }, onApprove = { body ->
            approved = body
            preview = null
            launcher.launch("bancolombia-fixture.json")
        })
    }
}

@Composable
private fun FixturePreview(initial: FixtureBody, onDismiss: () -> Unit, onApprove: (FixtureBody) -> Unit) {
    var text by remember(initial) { mutableStateOf(initial.text) }
    var reviewed by remember(initial) { mutableStateOf(false) }
    val body = remember(text) { MessageMasker.maskForFixture(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fixture_preview)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.fixture_warning))
                OutlinedTextField(text, { input ->
                    text = MessageMasker.maskForFixture(input)?.text.orEmpty()
                    reviewed = false
                }, label = { Text(stringResource(R.string.fixture_body)) })
                body?.let { Text(FixtureExport.json(it)) }
                Row(Modifier.toggleable(value = reviewed, role = Role.Checkbox, onValueChange = { reviewed = it })) {
                    Checkbox(checked = reviewed, onCheckedChange = null)
                    Text(stringResource(R.string.fixture_reviewed))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { body?.let(onApprove) }, enabled = reviewed && body != null) {
                Text(stringResource(R.string.fixture_choose_file))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
