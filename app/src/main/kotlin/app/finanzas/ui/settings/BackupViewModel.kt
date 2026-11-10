package app.finanzas.ui.settings

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.finanzas.FinanzasApp
import app.finanzas.R
import app.finanzas.backup.BackupResult
import app.finanzas.backup.BackupSnapshot
import app.finanzas.backup.BackupSummary
import app.finanzas.backup.CsvExport
import app.finanzas.backup.PreparedRestore
import app.finanzas.data.db.LedgerStatus
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.ui.components.Labels
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupUi {
    data object Idle : BackupUi

    data object Working : BackupUi

    data class Exported(val summary: BackupSummary) : BackupUi

    data class Preview(val summary: BackupSummary) : BackupUi

    data class Restored(val summary: BackupSummary) : BackupUi

    data class CsvDone(val rows: Int) : BackupUi

    data class Error(val code: String) : BackupUi
}

/** Backup flows (F09-F11). Passphrases are CharArrays cleared after use; never saved state. */
class BackupViewModel(private val app: FinanzasApp) : ViewModel() {
    private val container = app.container
    private val _ui = MutableStateFlow<BackupUi>(BackupUi.Idle)
    val ui: StateFlow<BackupUi> = _ui.asStateFlow()
    private var pending: BackupSnapshot? = null

    fun reset() {
        pending = null
        _ui.value = BackupUi.Idle
    }

    fun export(uri: Uri, passphrase: CharArray) = launchWork {
        val result = container.backup.export(passphrase) { app.contentResolver.openOutputStream(uri, "w") }
        passphrase.fill('\u0000')
        when (result) {
            is BackupResult.Ok -> {
                container.diagnostics.recordBackup(System.currentTimeMillis())
                BackupUi.Exported(result.summary)
            }
            is BackupResult.Failed -> {
                deleteQuietly(uri)
                BackupUi.Error(result.error.name)
            }
        }
    }

    fun prepare(uri: Uri, passphrase: CharArray) = launchWork {
        val result = container.backup.prepare(passphrase) { app.contentResolver.openInputStream(uri) }
        passphrase.fill('\u0000')
        when (result) {
            is PreparedRestore.Ready -> {
                pending = result.snapshot
                BackupUi.Preview(result.summary)
            }
            is PreparedRestore.Failed -> BackupUi.Error(
                result.error.name + if (result.detail.isEmpty()) "" else ":" + result.detail
            )
        }
    }

    fun applyRestore() = launchWork {
        val snapshot = pending ?: return@launchWork BackupUi.Error("NO_PREVIEW")
        pending = null
        when (val result = container.backup.apply(snapshot)) {
            is BackupResult.Ok -> {
                container.diagnostics.recordRestore(System.currentTimeMillis())
                BackupUi.Restored(result.summary)
            }
            is BackupResult.Failed -> BackupUi.Error(result.error.name)
        }
    }

    fun exportCsv(uri: Uri) = launchWork {
        val snapshot = container.backup.snapshot()
        val accounts = snapshot.accounts.associate { it.id to it.label }
        val categories = snapshot.categories.associate { it.id to it.name }
        val rows = snapshot.transactions
            .filter { it.status == LedgerStatus.CONFIRMED || it.status == LedgerStatus.PENDING }
            .sortedBy { it.occurredAt }
            .map { t ->
                CsvExport.Row(
                    date = LedgerTime.display(LedgerTime.fromStorage(t.occurredAt)),
                    type = app.getString(Labels.type(t.type)),
                    status = app.getString(Labels.status(t.status)),
                    account = t.accountId?.let(accounts::get).orEmpty(),
                    category = t.categoryId?.let(categories::get).orEmpty(),
                    amount = Money.editable(t.amountMinor).replace(".", ""),
                    note = t.note.orEmpty()
                )
            }
        val text = CsvExport.build(app.getString(R.string.csv_header).split(";"), rows)
        try {
            withContext(Dispatchers.IO) {
                (app.contentResolver.openOutputStream(uri, "w") ?: throw IOException("NO_STREAM")).use {
                    it.write(text.toByteArray(Charsets.UTF_8))
                }
            }
            BackupUi.CsvDone(rows.size)
        } catch (e: IOException) {
            deleteQuietly(uri)
            BackupUi.Error("WRITE_FAILED")
        }
    }

    private fun launchWork(block: suspend () -> BackupUi) {
        _ui.value = BackupUi.Working
        viewModelScope.launch { _ui.value = block() }
    }

    /** Best effort; the provider may refuse deletion (docs/04). */
    private suspend fun deleteQuietly(uri: Uri) {
        withContext(Dispatchers.IO) {
            try {
                DocumentsContract.deleteDocument(app.contentResolver, uri)
            } catch (e: FileNotFoundException) {
                Unit
            } catch (e: UnsupportedOperationException) {
                Unit
            } catch (e: SecurityException) {
                Unit
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application: Application = checkNotNull(this[APPLICATION_KEY])
                BackupViewModel(application as FinanzasApp)
            }
        }
    }
}
