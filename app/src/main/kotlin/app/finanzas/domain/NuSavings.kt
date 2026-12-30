package app.finanzas.domain

import app.finanzas.capture.SupportedBanks
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.NuKind
import app.finanzas.data.db.NuPositionEntity
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID

data class NuBreakdown(val cdt: Long, val pockets: Long, val available: Long?)

object NuSavings {
    const val MAX_NAME = 40
    private const val MAX_DIGITS = 4
    private const val FIRST_YEAR = 1900
    private const val LAST_YEAR = 2100

    fun isNu(account: AccountEntity): Boolean =
        account.owned && account.bankId == SupportedBanks.NU && account.currency == "COP"

    fun validName(name: String): Boolean = name.isNotBlank() &&
        name == name.trim() &&
        name.length <= MAX_NAME &&
        name.none { it.isISOControl() } &&
        name.count(Char::isDigit) <= MAX_DIGITS

    fun valid(row: NuPositionEntity): Boolean {
        if (!validName(row.name) || row.amountMinor <= 0L) return false
        val validId = try {
            UUID.fromString(row.id).toString() == row.id
        } catch (_: IllegalArgumentException) {
            false
        }
        return validId &&
            when (row.kind) {
                NuKind.POCKET -> row.maturity == null
                NuKind.CDT -> validDate(row.maturity)
            }
    }

    private fun validDate(value: String?): Boolean = try {
        value != null && LocalDate.parse(value).year in FIRST_YEAR..LAST_YEAR
    } catch (_: DateTimeParseException) {
        false
    }

    /** A later debit may make the saved breakdown stale. Never infer a redemption. */
    fun breakdown(total: Long?, rows: List<NuPositionEntity>): NuBreakdown? = try {
        var cdt = 0L
        var pockets = 0L
        for (row in rows) {
            when (row.kind) {
                NuKind.CDT -> cdt = Math.addExact(cdt, row.amountMinor)
                NuKind.POCKET -> pockets = Math.addExact(pockets, row.amountMinor)
            }
        }
        val reserved = Math.addExact(cdt, pockets)
        NuBreakdown(cdt, pockets, total?.takeIf { it >= reserved }?.let { it - reserved })
    } catch (_: ArithmeticException) {
        null
    }
}
