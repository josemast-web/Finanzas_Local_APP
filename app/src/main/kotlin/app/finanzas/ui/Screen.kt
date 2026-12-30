package app.finanzas.ui

import androidx.annotation.StringRes
import app.finanzas.R

/** Destinations. Tabs are the bottom navigation roots (docs/11 section 10). */
enum class Dest(@StringRes val title: Int, val tab: Boolean = false) {
    HOME(R.string.nav_home, tab = true),
    MOVEMENTS(R.string.nav_movements, tab = true),
    PENDING(R.string.nav_pending, tab = true),
    SETTINGS(R.string.nav_settings, tab = true),
    DETAIL(R.string.movement_detail),
    FORM(R.string.new_movement),
    ACCOUNTS(R.string.settings_accounts),
    NU(R.string.nu_title),
    ACCOUNT_FORM(R.string.account_form_title),
    CATEGORIES(R.string.settings_categories),
    TAGS(R.string.tags_title),
    RULES(R.string.rules_title),
    PREFERENCES(R.string.pref_title),
    PERMISSIONS(R.string.permissions_title),
    CAPTURE(R.string.capture_title),
    SOURCES(R.string.sources_title),
    DIAGNOSTICS(R.string.diagnostics_title),
    BUDGETS(R.string.budgets_title),
    STATEMENT(R.string.statement_title),
    EMAIL_IMPORT(R.string.email_import_title),
    RECURRING(R.string.recurring_title),
    IGNORED(R.string.ignored_title),
    BACKUP(R.string.settings_backup)
}

/** A destination with an optional ID argument and flag. Only IDs and dates, never message content. */
data class Route(val dest: Dest, val arg: String? = null, val flag: Boolean = false)

/** Back stack encoded as plain text for rememberSaveable. */
object RouteCodec {
    private const val ROUTE_SEP = "|"
    private const val FIELD_SEP = "~"

    fun encode(stack: List<Route>): String = stack.joinToString(ROUTE_SEP) {
        listOf(it.dest.name, it.arg.orEmpty(), it.flag.toString()).joinToString(FIELD_SEP)
    }

    fun decode(text: String): List<Route> = text.split(ROUTE_SEP).mapNotNull { part ->
        val fields = part.split(FIELD_SEP)
        val dest = Dest.entries.firstOrNull { it.name == fields.getOrNull(0) } ?: return@mapNotNull null
        Route(dest, fields.getOrNull(1)?.ifEmpty { null }, fields.getOrNull(2) == "true")
    }.ifEmpty { listOf(Route(Dest.HOME)) }
}
