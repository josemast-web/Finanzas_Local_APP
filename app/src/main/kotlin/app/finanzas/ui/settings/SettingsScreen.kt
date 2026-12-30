package app.finanzas.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import app.finanzas.R
import app.finanzas.ui.Dest
import app.finanzas.ui.components.IconTile
import app.finanzas.ui.components.RowGroup
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.theme.LocalSpacing

private data class SettingsEntry(val dest: Dest, val title: Int, val description: Int)

private val groups = listOf(
    R.string.settings_group_general to listOf(
        SettingsEntry(Dest.ACCOUNTS, R.string.settings_accounts, R.string.settings_accounts_desc),
        SettingsEntry(Dest.PREFERENCES, R.string.pref_title, R.string.pref_description),
        SettingsEntry(Dest.BACKUP, R.string.settings_backup, R.string.settings_backup_desc)
    ),
    R.string.settings_group_organize to listOf(
        SettingsEntry(Dest.CATEGORIES, R.string.settings_categories, R.string.settings_categories_desc),
        SettingsEntry(Dest.BUDGETS, R.string.budgets_title, R.string.pref_budgets),
        SettingsEntry(Dest.RECURRING, R.string.recurring_title, R.string.pref_recurring),
        SettingsEntry(Dest.RULES, R.string.rules_title, R.string.rules_description),
        SettingsEntry(Dest.TAGS, R.string.tags_title, R.string.pref_tags),
        SettingsEntry(Dest.IGNORED, R.string.ignored_title, R.string.ignored_desc)
    ),
    R.string.settings_group_capture to listOf(
        SettingsEntry(Dest.PERMISSIONS, R.string.permissions_title, R.string.permissions_desc),
        SettingsEntry(Dest.CAPTURE, R.string.settings_capture, R.string.settings_capture_desc),
        SettingsEntry(Dest.SOURCES, R.string.settings_sources, R.string.settings_sources_desc),
        SettingsEntry(Dest.EMAIL_IMPORT, R.string.email_import_title, R.string.email_import_settings_desc),
        SettingsEntry(Dest.STATEMENT, R.string.statement_title, R.string.settings_statement_desc),
        SettingsEntry(Dest.DIAGNOSTICS, R.string.settings_diagnostics, R.string.settings_diagnostics_desc)
    )
)

@Composable
fun SettingsScreen(onOpen: (Dest) -> Unit) {
    val spacing = LocalSpacing.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenPadding).padding(bottom = spacing.l)
    ) {
        groups.forEach { (title, entries) ->
            SectionHeader(
                stringResource(title),
                Modifier.padding(vertical = spacing.s)
            )
            RowGroup(entries) { entry -> SettingsRow(entry, onOpen) }
        }
    }
}

@Composable
private fun SettingsRow(entry: SettingsEntry, onOpen: (Dest) -> Unit) {
    ListItem(
        leadingContent = { IconTile(entryIcon(entry.dest)) },
        headlineContent = { Text(stringResource(entry.title)) },
        supportingContent = { Text(stringResource(entry.description)) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier
            .heightIn(min = LocalSpacing.current.minRowHeight)
            .clickable { onOpen(entry.dest) }
    )
}

/** Every settings entry has its own mark; the title beside it carries the meaning. */
@Composable
private fun entryIcon(dest: Dest): ImageVector = when (dest) {
    Dest.ACCOUNTS -> ImageVector.vectorResource(R.drawable.ic_cat_money)
    Dest.PREFERENCES -> Icons.Outlined.Settings
    Dest.BACKUP -> Icons.Outlined.Lock
    Dest.CATEGORIES -> ImageVector.vectorResource(R.drawable.ic_cat_bag)
    Dest.BUDGETS -> ImageVector.vectorResource(R.drawable.ic_cat_receipt)
    Dest.RECURRING -> Icons.Outlined.DateRange
    Dest.RULES -> Icons.Outlined.Build
    Dest.TAGS -> Icons.Outlined.Star
    Dest.IGNORED -> Icons.Outlined.Delete
    Dest.PERMISSIONS -> Icons.Outlined.CheckCircle
    Dest.CAPTURE -> Icons.Outlined.Notifications
    Dest.SOURCES -> ImageVector.vectorResource(R.drawable.ic_cat_phone)
    Dest.EMAIL_IMPORT -> Icons.Outlined.Email
    Dest.STATEMENT -> Icons.AutoMirrored.Outlined.List
    Dest.DIAGNOSTICS -> Icons.Outlined.Info
    else -> Icons.Outlined.Settings
}
