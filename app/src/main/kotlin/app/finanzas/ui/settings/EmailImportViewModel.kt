package app.finanzas.ui.settings

import android.database.SQLException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.finanzas.FinanzasApp
import app.finanzas.R
import app.finanzas.backup.BackupService
import app.finanzas.data.EmailCommit
import app.finanzas.data.EmailReview
import app.finanzas.data.EmailSaved
import app.finanzas.domain.EmailBatch
import app.finanzas.domain.EmailJson
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class EmailImportUi(
    val batch: EmailBatch? = null,
    val review: EmailReview? = null,
    val saved: EmailSaved? = null,
    val error: Int? = null,
    val busy: Boolean = false
)

internal class EmailImportViewModel(private val app: FinanzasApp) : ViewModel() {
    private val repository = app.container.emailImport
    private val _state = MutableStateFlow(EmailImportUi())
    val state = _state.asStateFlow()

    fun open(uri: Uri) = work(EmailImportUi()) {
        val bytes = app.contentResolver.openInputStream(uri)?.use { BackupService.readBounded(it, EmailJson.MAX_BYTES) }
        val batch = bytes?.let {
            try {
                EmailJson.read(it)
            } finally {
                it.fill(0)
            }
        }
        if (batch == null) {
            EmailImportUi(error = R.string.email_import_file_error)
        } else {
            EmailImportUi(batch = batch, review = repository.preview(batch))
        }
    }

    fun commit(selected: Set<Int>) {
        val current = _state.value
        val batch = current.batch ?: return
        val review = current.review ?: return
        work(current) {
            when (val result = repository.commit(batch, review, selected)) {
                is EmailCommit.Saved -> EmailImportUi(saved = result.counts)
                is EmailCommit.Stale -> current.copy(review = result.review, error = R.string.email_import_stale)
            }
        }
    }

    private fun work(fallback: EmailImportUi, block: suspend () -> EmailImportUi) {
        if (_state.value.busy) return
        _state.value = fallback.copy(busy = true, error = null)
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                try {
                    block()
                } catch (_: IOException) {
                    fallback.copy(error = R.string.email_import_file_error)
                } catch (_: SecurityException) {
                    fallback.copy(error = R.string.email_import_file_error)
                } catch (_: IllegalArgumentException) {
                    fallback.copy(error = R.string.email_import_file_error)
                } catch (_: SQLException) {
                    fallback.copy(error = R.string.email_import_storage_error)
                }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { EmailImportViewModel(checkNotNull(this[APPLICATION_KEY]) as FinanzasApp) }
        }
    }
}
