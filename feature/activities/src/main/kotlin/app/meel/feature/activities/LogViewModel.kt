package app.meel.feature.activities

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.Gpx
import app.meel.core.model.Activity
import app.meel.core.model.Units
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private enum class Import { ADDED, UPDATED, FAILED }

data class LogState(val units: Units, val activities: List<Activity>)

@HiltViewModel
class LogViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    account: Account,
    private val repository: ActivityRepository,
) : ViewModel() {
    val state = combine(account.profile, repository.activities) { profile, all -> LogState(profile?.units ?: Units.METRIC, all) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val message = MutableStateFlow<String?>(null)
    val isImporting = MutableStateFlow(false)

    fun import(files: List<Uri>) = viewModelScope.launch(Dispatchers.IO) {
        isImporting.value = true
        message.value = null
        val results = files.map { uri ->
            try {
                val (activity, points) = checkNotNull(context.contentResolver.openInputStream(uri)).use(Gpx::read)
                if (repository.add(activity, points)) Import.ADDED else Import.UPDATED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // any broken file counts as not imported
                Log.w("LogViewModel", "GPX import failed: ${e.javaClass.simpleName}") // the message could quote the file
                Import.FAILED
            }
        }
        message.value = summary(results)
        isImporting.value = false
    }

    private fun summary(results: List<Import>): String {
        val added = results.count { it == Import.ADDED }
        val updated = results.count { it == Import.UPDATED }
        val failed = results.count { it == Import.FAILED }
        if (failed == results.size) return "No GPX track with times found"
        return listOfNotNull(
            "Imported $added".takeIf { added > 0 },
            "$updated updated".takeIf { updated > 0 },
            "$failed could not be read".takeIf { failed > 0 },
        ).joinToString(", ")
    }
}
