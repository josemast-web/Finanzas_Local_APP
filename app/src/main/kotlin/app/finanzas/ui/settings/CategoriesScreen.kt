package app.finanzas.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import app.finanzas.domain.CategoryStyle
import app.finanzas.ui.components.ChoiceDialog
import app.finanzas.ui.components.IconTile
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.RowGroup
import app.finanzas.ui.components.categoryColor
import app.finanzas.ui.components.categoryIcon
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun CategoriesScreen(
    categories: List<CategoryEntity>?,
    onCreate: (String, CategoryKind, String, String, String?) -> Unit,
    onArchive: (CategoryEntity, Boolean) -> Unit,
    onUpdate: (CategoryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var archiving by remember { mutableStateOf<CategoryEntity?>(null) }
    if (categories == null) {
        LoadingContent(modifier)
        return
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalSpacing.current.screenPadding)) {
        RowGroup(categories) { category ->
            ListItem(
                headlineContent = { Text(category.name) },
                leadingContent = {
                    IconTile(
                        categoryIcon(CategoryStyle.iconOf(category)),
                        categoryColor(CategoryStyle.colorOf(category))
                    )
                },
                supportingContent = {
                    Text(
                        (
                            categories.firstOrNull { it.id == category.parentId }?.name
                                ?: stringResource(Labels.categoryKind(category.kind))
                            ) +
                            if (category.archived) " - " + stringResource(R.string.account_archived) else ""
                    )
                },
                trailingContent = {
                    TextButton(onClick = {
                        if (!category.archived &&
                            categories.any { it.parentId == category.id && !it.archived }
                        ) {
                            archiving = category
                        } else {
                            onArchive(category, !category.archived)
                        }
                    }) {
                        Text(
                            stringResource(
                                if (category.archived) R.string.account_unarchive else R.string.account_archive
                            )
                        )
                    }
                },
                modifier = Modifier.clickable { editing = category }
            )
        }
        Button(onClick = {
            adding = true
        }, modifier = Modifier.padding(top = LocalSpacing.current.m)) { Text(stringResource(R.string.categories_add)) }
    }
    if (adding || editing != null) {
        CategoryEditor(editing, categories, { category ->
            if (editing ==
                null
            ) {
                onCreate(category.name, category.kind, category.colorKey, category.iconKey, category.parentId)
            } else {
                onUpdate(category)
            }
            adding = false
            editing = null
        }) {
            adding = false
            editing = null
        }
    }
    archiving?.let { category ->
        AlertDialog(
            onDismissRequest = { archiving = null },
            title = { Text(stringResource(R.string.account_archive)) },
            text = { Text(stringResource(R.string.category_archive_children)) },
            confirmButton = {
                TextButton(onClick = {
                    onArchive(category, true)
                    archiving = null
                }) { Text(stringResource(R.string.account_archive)) }
            },
            dismissButton = { TextButton(onClick = { archiving = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun CategoryEditor(
    existing: CategoryEntity?,
    all: List<CategoryEntity>,
    onSave: (CategoryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(existing ?: CategoryEntity("", "", CategoryKind.EXPENSE, 0, false, false)) }
    var picking by remember { mutableStateOf(false) }
    val parents = all.filter { !it.archived && it.parentId == null && it.id != draft.id && it.kind == draft.kind }
    val hasChildren = all.any { it.parentId == draft.id }
    val valid = draft.name.trim().length in 1..30 && CategoryStyle.valid(draft, all)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_categories)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = draft.name, onValueChange = {
                    draft =
                        draft.copy(name = it.filterNot(Char::isISOControl).take(31))
                }, label = { Text(stringResource(R.string.category_name)) })
                if (draft.name.length > 30) Text(stringResource(R.string.error_category_name))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    CategoryKind.entries.forEach { kind ->
                        FilterChip(selected = kind == draft.kind, enabled = !hasChildren, onClick = {
                            draft =
                                draft.copy(kind = kind, parentId = null)
                        }, label = { Text(stringResource(Labels.categoryKind(kind))) })
                    }
                }
                Text(stringResource(R.string.category_color))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    CategoryStyle.colors.forEachIndexed { index, key ->
                        FilterChip(
                            selected = key == draft.colorKey,
                            onClick = { draft = draft.copy(colorKey = key) },
                            leadingIcon = {
                                Icon(categoryIcon(CategoryStyle.iconOf(draft)), null, tint = categoryColor(key))
                            },
                            label = { Text(stringResource(COLOR_LABELS[index])) }
                        )
                    }
                }
                Text(stringResource(R.string.category_icon))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.xs)) {
                    CategoryStyle.icons.forEachIndexed { index, key ->
                        FilterChip(selected = key == draft.iconKey, onClick = {
                            draft = draft.copy(iconKey = key)
                        }, leadingIcon = {
                            Icon(categoryIcon(CategoryStyle.iconOf(draft.copy(iconKey = key))), null)
                        }, label = { Text(stringResource(ICON_LABELS[index])) })
                    }
                }
                TextButton(enabled = !hasChildren, onClick = { picking = true }) {
                    Text(
                        stringResource(R.string.category_parent) + ": " +
                            (all.firstOrNull { it.id == draft.parentId }?.name ?: stringResource(R.string.no_category))
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(draft) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
    if (picking) {
        ChoiceDialog(stringResource(R.string.category_parent), listOf<CategoryEntity?>(null) + parents, {
            it?.name
                ?: stringResource(R.string.no_category)
        }, {
            draft = draft.copy(parentId = it?.id)
            picking = false
        }) {
            picking =
                false
        }
    }
}

private val COLOR_LABELS =
    listOf(R.string.color_blue, R.string.color_purple, R.string.color_teal, R.string.color_orange, R.string.color_gray)
private val ICON_LABELS =
    listOf(
        R.string.icon_auto, R.string.icon_home, R.string.icon_favorite, R.string.icon_star, R.string.icon_build,
        R.string.icon_food, R.string.icon_car, R.string.icon_bag, R.string.icon_receipt, R.string.icon_health,
        R.string.icon_school, R.string.icon_phone, R.string.icon_movie, R.string.icon_flight, R.string.icon_gift,
        R.string.icon_pet, R.string.icon_money
    )
