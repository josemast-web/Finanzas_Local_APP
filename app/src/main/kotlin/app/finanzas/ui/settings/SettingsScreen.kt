package app.finanzas.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.ui.Dest
import app.finanzas.ui.theme.LocalSpacing

private data class SettingsEntry(val dest: Dest, val title: Int, val description: Int)

private val entries = listOf(
    SettingsEntry(Dest.ACCOUNTS, R.string.settings_accounts, R.string.settings_accounts_desc),
    SettingsEntry(Dest.CATEGORIES, R.string.settings_categories, R.string.settings_categories_desc),
    SettingsEntry(Dest.RULES, R.string.rules_title, R.string.rules_description),
    SettingsEntry(Dest.TAGS, R.string.tags_title, R.string.tags_description),
    SettingsEntry(Dest.STATEMENT, R.string.statement_title, R.string.statement_settings_desc),
    SettingsEntry(Dest.BUDGETS, R.string.budgets_title, R.string.budgets_settings_desc),
    SettingsEntry(Dest.RECURRING, R.string.recurring_title, R.string.recurring_settings_desc),
    SettingsEntry(Dest.BACKUP, R.string.settings_backup, R.string.settings_backup_desc),
    SettingsEntry(Dest.CAPTURE, R.string.settings_capture, R.string.settings_capture_desc),
    SettingsEntry(Dest.SOURCES, R.string.settings_sources, R.string.settings_sources_desc),
    SettingsEntry(Dest.DIAGNOSTICS, R.string.settings_diagnostics, R.string.settings_diagnostics_desc)
)

@Composable
fun SettingsScreen(onOpen: (Dest) -> Unit) {
    val spacing = LocalSpacing.current
    run {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            entries.forEach { entry ->
                ListItem(
                    headlineContent = { Text(stringResource(entry.title)) },
                    supportingContent = { Text(stringResource(entry.description)) },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
                    },
                    modifier = Modifier
                        .heightIn(min = spacing.minRowHeight)
                        .clickable { onOpen(entry.dest) }
                )
                HorizontalDivider()
            }
        }
    }
}
