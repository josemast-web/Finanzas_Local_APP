package app.finanzas.ui.planning

import android.app.Application
import android.database.SQLException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.finanzas.FinanzasApp
import app.finanzas.backup.BackupService
import app.finanzas.data.StatementDraft
import app.finanzas.data.StatementResult
import app.finanzas.data.db.StatementCounts
import app.finanzas.domain.StatementCsv
import app.finanzas.domain.StatementDate
import app.finanzas.domain.StatementFile
import app.finanzas.domain.StatementMapping
import app.finanzas.domain.StatementParse
import app.finanzas.domain.StatementReview
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class StatementUi(
    val accountId: String? = null,
    val mapping: StatementMapping? = null,
    val file: StatementFile? = null,
    val draft: StatementDraft? = null,
    val review: StatementReview? = null,
    val saved: StatementCounts? = null,
    val error: StatementError? = null,
    val busy: Boolean = false
)

sealed interface StatementError {
    data object File : StatementError
    data object Mapping : StatementError
    data object Period : StatementError
    data object Duplicate : StatementError
    data object Stale : StatementError
    data object Storage : StatementError
    data class Row(val number: Int) : StatementError
}

class StatementViewModel(private val application: FinanzasApp) : ViewModel() {
    private val repository = application.container.statements
    private val _state = MutableStateFlow(StatementUi())
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun account(id: String) = work {
        StatementUi(accountId = id, mapping = repository.profile(id))
    }

    fun open(uri: Uri) = work { current ->
        val account = current.accountId ?: return@work current
        val bytes = try {
            application.contentResolver.openInputStream(uri)?.use {
                BackupService.readBounded(it, StatementCsv.MAX_BYTES)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        val file = bytes?.let {
            try {
                StatementCsv.read(it)
            } finally {
                it.fill(0)
            }
        }
        val error = when {
            file == null -> StatementError.File
            repository.wasImported(account, file.sha256) -> StatementError.Duplicate
            else -> null
        }
        current.copy(file = file.takeIf { error == null }, draft = null, review = null, saved = null, error = error)
    }

    fun preview(mapping: StatementMapping, periodStart: String, periodEnd: String) = work { current ->
        val id = current.accountId ?: return@work current
        val file = current.file ?: return@work current
        when (val result = StatementCsv.parse(file, mapping)) {
            StatementParse.InvalidMapping -> current.copy(error = StatementError.Mapping)
            is StatementParse.InvalidRow -> current.copy(error = StatementError.Row(result.row))
            is StatementParse.Ok -> review(
                current,
                StatementDraftInput(id, file.sha256, mapping, result, periodStart, periodEnd)
            )
        }
    }

    fun commit(selected: Set<Int>) = work { current ->
        val draft = current.draft ?: return@work current
        val review = current.review ?: return@work current
        when (val result = repository.commit(draft, review, selected)) {
            is StatementResult.Ok -> {
                application.container.appScope.launch { application.container.planning.detect() }
                StatementUi(accountId = draft.accountId, mapping = draft.mapping, saved = result.value)
            }
            StatementResult.Duplicate -> StatementUi(
                accountId = draft.accountId,
                mapping = current.mapping,
                error = StatementError.Duplicate
            )
            StatementResult.Stale -> when (val fresh = repository.preview(draft)) {
                is StatementResult.Ok -> current.copy(review = fresh.value, error = StatementError.Stale)
                else -> StatementUi(
                    accountId = draft.accountId,
                    mapping = current.mapping,
                    error = StatementError.Stale
                )
            }
        }
    }

    fun reset() {
        job?.cancel()
        _state.value = StatementUi()
    }

    private suspend fun review(current: StatementUi, input: StatementDraftInput): StatementUi {
        val lines = input.parsed.lines
        val first = lines.minOf { it.date }
        val last = lines.maxOf { it.date }
        val start = parseDate(input.start, first)
        val end = parseDate(input.end, last)
        if (start == null || end == null) return current.copy(error = StatementError.Period)
        if (start > first || end < last) return current.copy(error = StatementError.Period)
        val draft = StatementDraft(input.accountId, input.sha, input.mapping, lines, start..end)
        return when (val result = repository.preview(draft)) {
            is StatementResult.Ok -> current.copy(file = null, draft = draft, review = result.value)
            StatementResult.Duplicate -> current.copy(file = null, error = StatementError.Duplicate)
            StatementResult.Stale -> current.copy(file = null, error = StatementError.Stale)
        }
    }

    private fun parseDate(text: String, fallback: LocalDate): LocalDate? = try {
        if (text.isBlank()) {
            fallback
        } else {
            LocalDate.parse(text.trim(), StatementDate.ISO.formatter)
                .takeIf { it.year in 1..StatementCsv.MAX_YEAR }
        }
    } catch (_: DateTimeParseException) {
        null
    }

    private fun work(block: suspend (StatementUi) -> StatementUi) {
        val current = _state.value
        if (current.busy) return
        _state.value = current.copy(busy = true, error = null)
        job = viewModelScope.launch {
            _state.value = kotlinx.coroutines.withContext(Dispatchers.IO) {
                try {
                    block(current.copy(error = null))
                } catch (_: SQLException) {
                    current.copy(error = StatementError.Storage)
                }
            }
        }
    }

    private data class StatementDraftInput(
        val accountId: String,
        val sha: String,
        val mapping: StatementMapping,
        val parsed: StatementParse.Ok,
        val start: String,
        val end: String
    )

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application: Application = checkNotNull(this[APPLICATION_KEY])
                StatementViewModel(application as FinanzasApp)
            }
        }
    }
}
