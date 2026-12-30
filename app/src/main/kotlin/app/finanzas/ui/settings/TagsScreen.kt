package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import app.finanzas.data.db.TagEntity
import app.finanzas.ui.components.RowGroup
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun TagsScreen(tags: List<TagEntity>, onSave: (String?, String, Boolean) -> Unit) {
    var editing by remember { mutableStateOf<TagEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var name by remember(editing, adding) { mutableStateOf(editing?.name.orEmpty()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalSpacing.current.screenPadding)) {
        RowGroup(tags) { tag ->
            ListItem(headlineContent = { Text(tag.name) }, supportingContent = {
                if (tag.archived) Text(stringResource(R.string.account_archived))
            }, trailingContent = {
                Column {
                    TextButton(onClick = { editing = tag }) { Text(stringResource(R.string.edit)) }
                    TextButton(onClick = {
                        onSave(tag.id, tag.name, !tag.archived)
                    }) {
                        Text(stringResource(if (tag.archived) R.string.account_unarchive else R.string.account_archive))
                    }
                }
            })
        }
        Button(onClick = {
            adding = true
        }, modifier = Modifier.padding(top = LocalSpacing.current.m)) { Text(stringResource(R.string.tag_add)) }
    }
    if (adding || editing != null) {
        val valid =
            name.trim().length in 1..30 &&
                '|' !in name &&
                tags.none { it.id != editing?.id && it.name.equals(name.trim(), ignoreCase = true) }
        AlertDialog(
            onDismissRequest = {
                adding = false
                editing = null
            },
            title = { Text(stringResource(R.string.tags_title)) },
            text = {
                OutlinedTextField(value = name, onValueChange = {
                    name = it.filterNot(Char::isISOControl).take(31)
                }, label = { Text(stringResource(R.string.tag_name)) }, isError = !valid)
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    onSave(
                        editing?.id,
                        name,
                        editing?.archived ?: false
                    )
                    adding = false
                    editing = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    adding = false
                    editing = null
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
