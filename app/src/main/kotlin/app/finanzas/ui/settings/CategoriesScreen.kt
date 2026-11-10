package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun CategoriesScreen(
    categories: List<CategoryEntity>?,
    onCreate: (String, CategoryKind) -> Unit,
    onArchive: (CategoryEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    var adding by remember { mutableStateOf(false) }
    if (categories == null) {
        LoadingContent(modifier)
        return
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.screenPadding)) {
        categories.forEach { c ->
            ListItem(
                headlineContent = { Text(c.name) },
                supportingContent = {
                    Text(
                        stringResource(Labels.categoryKind(c.kind)) +
                            if (c.archived) " - " + stringResource(R.string.account_archived) else ""
                    )
                },
                trailingContent = {
                    TextButton(onClick = { onArchive(c, !c.archived) }) {
                        Text(stringResource(if (c.archived) R.string.account_unarchive else R.string.account_archive))
                    }
                }
            )
            HorizontalDivider()
        }
        Button(onClick = {
            adding = true
        }, modifier = Modifier.fillMaxWidth().padding(top = spacing.l).heightIn(min = spacing.xxxl)) {
            Text(stringResource(R.string.categories_add))
        }
    }
    if (adding) {
        AddCategoryDialog(onDismiss = { adding = false }) { name, kind ->
            onCreate(name, kind)
            adding = false
        }
    }
}

@Composable
private fun AddCategoryDialog(onDismiss: () -> Unit, onSave: (String, CategoryKind) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(CategoryKind.EXPENSE) }
    val valid = name.trim().length in 1..MAX_NAME
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.categories_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME + 1) },
                    label = { Text(stringResource(R.string.category_name)) },
                    isError = name.isNotEmpty() && !valid,
                    supportingText = {
                        if (name.isNotEmpty() &&
                            !valid
                        ) {
                            Text(stringResource(R.string.error_category_name))
                        }
                    },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)) {
                    CategoryKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = {
                            kind = k
                        }, label = { Text(stringResource(Labels.categoryKind(k))) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(name, kind) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

private const val MAX_NAME = 30
