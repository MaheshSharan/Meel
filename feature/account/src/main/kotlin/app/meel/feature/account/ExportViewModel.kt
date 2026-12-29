package app.meel.feature.account

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.Exported
import app.meel.core.data.writeGpxZip
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "Export"

data class ExportState(val isRunning: Boolean = false, val message: String? = null)

/** Writes every activity into one zip of GPX files. */
@HiltViewModel
class ExportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val repository: ActivityRepository,
) : ViewModel() {
    val state = MutableStateFlow(ExportState())

    fun export(target: Uri) {
        if (state.value.isRunning) return
        state.value = ExportState(isRunning = true)
        viewModelScope.launch {
            var isDone = false
            try {
                val out = checkNotNull(context.contentResolver.openOutputStream(target, "wt"))
                val result = writeGpxZip(out, repository.activities.first(), account.zones.first(), repository::points)
                isDone = result.written > 0
                state.value = ExportState(message = said(result))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // storage providers fail in many ways
                Log.w(TAG, "Export failed: ${e.javaClass.simpleName}")
                state.value = ExportState(message = context.getString(R.string.account_export_failed))
            } finally {
                // A half written or empty zip would pass for a complete one.
                if (!isDone) discard(target)
            }
        }
    }

    private fun discard(target: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
            .onFailure { Log.w(TAG, "Unfinished export stays: ${it.javaClass.simpleName}") }
    }

    private fun said(result: Exported): String {
        if (result.written == 0) return context.getString(R.string.account_nothing_to_export)
        if (result.withoutRoute == 0) return context.getString(R.string.account_exported, result.written)
        return context.getString(R.string.account_exported_left_out, result.written, result.withoutRoute)
    }
}
