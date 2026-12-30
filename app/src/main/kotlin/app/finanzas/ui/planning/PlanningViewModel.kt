package app.finanzas.ui.planning

import android.app.Application
import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.finanzas.FinanzasApp
import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.data.db.RecurringStatus
import app.finanzas.parser.ManualAmount
import app.finanzas.util.BogotaTime
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlanningViewModel(application: FinanzasApp) : ViewModel() {
    private val repository = application.container.planning
    private val nu = application.container.nu
    private val days = flow {
        while (true) {
            val now = ZonedDateTime.now(BogotaTime.ZONE)
            val day = now.toLocalDate()
            emit(day)
            delay(Duration.between(now, day.plusDays(1).atStartOfDay(BogotaTime.ZONE)).toMillis().coerceAtLeast(1L))
        }
    }
    val budgets = repository.budgets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    val progress = repository.progress(days).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    val series = repository.series.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    val upcoming = combine(days, repository.series) { today, rows ->
        val window = today.toString()..today.plusDays(UPCOMING_DAYS).toString()
        rows.filter { it.status == RecurringStatus.ACTIVE && it.nextDueDate in window }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    private val _action = MutableStateFlow<PlanningAction?>(null)
    val action = _action.asStateFlow()

    fun budget(categoryId: String, amount: String?, active: Boolean) = perform {
        val limit = amount?.let { ManualAmount.toMinorUnits(it) ?: return@perform false }
        repository.saveBudget(categoryId, limit, active)
    }

    fun series(id: String, status: RecurringStatus) = perform { repository.decideSeries(id, status) }

    fun changePosition(before: NuPositionEntity?, after: NuPositionEntity?) = perform { nu.change(before, after) }

    fun goal(id: String, plan: NuGoalEntity?) = perform { nu.goal(id, plan) }

    fun clearResult() {
        if (_action.value != PlanningAction.BUSY) _action.value = null
    }

    private fun perform(block: suspend () -> Boolean) {
        if (_action.value == PlanningAction.BUSY) return
        _action.value = PlanningAction.BUSY
        viewModelScope.launch(Dispatchers.IO) {
            val saved = try {
                block()
            } catch (_: SQLException) {
                false
            }
            _action.value = if (saved) PlanningAction.SAVED else PlanningAction.ERROR
        }
    }

    companion object {
        private const val UPCOMING_DAYS = 30L

        val Factory = viewModelFactory {
            initializer {
                val application: Application = checkNotNull(this[APPLICATION_KEY])
                PlanningViewModel(application as FinanzasApp)
            }
        }
    }
}

enum class PlanningAction { BUSY, SAVED, ERROR }
