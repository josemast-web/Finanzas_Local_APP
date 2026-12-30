package app.finanzas.data

import app.finanzas.domain.Appearance
import app.finanzas.domain.MonthlyTime
import app.finanzas.domain.ServiceBill
import app.finanzas.domain.SpendingLimits
import app.finanzas.domain.UserOptions
import java.time.LocalTime
import java.time.format.DateTimeParseException

/** Device-local options. Only fixed fields, digits, booleans and enum names. */
object OptionsCodec {
    fun encode(value: UserOptions): String {
        val fields = mutableListOf(
            value.appearance.name,
            value.hideFigures.toString(),
            value.movementView.toString(),
            value.historyMonths.toString(),
            value.marginDays.toString(),
            value.spending.enabled.toString(),
            value.spending.startDay.toString(),
            value.spending.levels.joinToString(",")
        )
        for (item in listOf(value.salary) + ServiceBill.entries.map { value.services.getValue(it) }) {
            fields.add(listOf(item.day, item.time, item.enabled, item.expectedMinor ?: "").joinToString(","))
        }
        return fields.joinToString("|")
    }

    fun decode(raw: String?): UserOptions {
        if (raw == null) return UserOptions()
        return try {
            val fields = raw.split('|').iterator()
            val appearance = Appearance.valueOf(fields.next())
            val hidden = fields.next().toBooleanStrict()
            val mode = fields.next().toInt()
            val history = fields.next().toInt()
            val margin = fields.next().toInt()
            val limits = SpendingLimits(
                fields.next().toBooleanStrict(),
                fields.next().toInt(),
                fields.next().split(',').map(String::toLong)
            )
            val salary = monthly(fields.next())
            val services = ServiceBill.entries.associateWith { monthly(fields.next()) }
            UserOptions(appearance, hidden, mode, history, margin, salary, services, limits)
                .takeIf { !fields.hasNext() && it.valid() } ?: UserOptions()
        } catch (_: IllegalArgumentException) {
            UserOptions()
        } catch (_: NoSuchElementException) {
            UserOptions()
        } catch (_: DateTimeParseException) {
            UserOptions()
        }
    }

    private fun monthly(text: String): MonthlyTime {
        val values = text.split(',').iterator()
        val day = values.next().toInt()
        val time = LocalTime.parse(values.next())
        val enabled = values.next().toBooleanStrict()
        val amount = values.next().ifBlank { null }?.toLong()
        require(!values.hasNext())
        return MonthlyTime(day, time, enabled, amount)
    }
}
