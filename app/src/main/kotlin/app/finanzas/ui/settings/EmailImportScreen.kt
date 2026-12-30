package app.finanzas.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.ui.components.GroupedRow
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.theme.LocalSpacing

@Composable
internal fun EmailImportScreen(vm: EmailImportViewModel = viewModel(factory = EmailImportViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::open)
    }
    val spacing = LocalSpacing.current
    val review = state.review
    var selected by remember(review) { mutableStateOf(emptySet<Int>()) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.s)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                Text(stringResource(R.string.email_import_help))
                OutlinedButton(enabled = !state.busy, onClick = { picker.launch(arrayOf("*/*")) }) {
                    Text(stringResource(R.string.email_import_open))
                }
            }
        }
        state.error?.let { error -> item { WarningBanner(stringResource(error)) } }
        if (state.busy) item { LoadingContent() }
        state.saved?.let { saved ->
            item {
                Text(
                    stringResource(
                        R.string.email_import_result,
                        saved.confirmed,
                        saved.pending,
                        saved.skippedPossible,
                        saved.repeated
                    )
                )
            }
        }
        if (review != null) {
            val confirmed = review.new.count { it.reason == null }
            item {
                Text(
                    stringResource(
                        R.string.email_import_preview,
                        confirmed,
                        review.new.size - confirmed,
                        review.repeated,
                        review.excluded,
                        review.invalid
                    )
                )
            }
            if (review.new.isNotEmpty() || selected.isNotEmpty()) {
                item {
                    Button(enabled = !state.busy, onClick = { vm.commit(selected) }) {
                        Text(stringResource(R.string.email_import_commit, review.new.size + selected.size))
                    }
                }
            }
            if (review.possible.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.email_import_possible, review.possible.size),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(stringResource(R.string.email_import_possible_help))
                }
                items(review.possible, key = { it.movement.row }) { entry ->
                    val movement = entry.movement
                    GroupedRow(0, 1) {
                        ListItem(
                            headlineContent = { Text(movement.kind.label) },
                            supportingContent = {
                                Text(
                                    stringResource(
                                        R.string.email_import_possible_row,
                                        movement.row,
                                        LedgerTime.display(movement.time.occurredAt),
                                        Money.format(movement.amountMinor)
                                    )
                                )
                            },
                            trailingContent = {
                                Checkbox(movement.row in selected, onCheckedChange = null, enabled = !state.busy)
                            },
                            modifier = Modifier.toggleable(
                                movement.row in selected,
                                enabled = !state.busy,
                                role = Role.Checkbox
                            ) { checked ->
                                selected = if (checked) selected + movement.row else selected - movement.row
                            }
                        )
                    }
                }
            }
        }
    }
}
