package app.meel.feature.activities

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.AddResult
import app.meel.core.data.Gpx
import app.meel.core.model.Activity
import app.meel.core.model.ActivityType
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

data class LogState(val units: Units, val activities: List<Activity>)

/** Those of [type], or of both when null, whose title or note holds [query]. */
internal fun List<Activity>.matching(type: ActivityType?, query: String): List<Activity> {
    val words = query.trim()
    return filter { (type == null || it.type == type) && (it.title.contains(words, ignoreCase = true) || it.note.contains(words, ignoreCase = true)) }
}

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

    /** One import at a time: two of the same files would race each other past the check for what is already here. */
    fun import(files: List<Uri>) {
        if (!isImporting.compareAndSet(expect = false, update = true)) return
        read(files)
    }

    private fun read(files: List<Uri>) = viewModelScope.launch(Dispatchers.IO) {
        message.value = null
        // Null for a file that could not be read.
        val results = files.map { uri ->
            try {
                val (activity, points) = checkNotNull(context.contentResolver.openInputStream(uri)).use(Gpx::read)
                repository.add(activity, points)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // any broken file counts as not imported
                Log.w("LogViewModel", "GPX import failed: ${e.javaClass.simpleName}") // the message could quote the file
                null
            }
        }
        message.value = summary(results)
        isImporting.value = false
    }
}

/** How an import went, null standing for a file that could not be read. */
internal fun summary(results: List<AddResult?>): String {
    val added = results.count { it == AddResult.ADDED }
    val updated = results.count { it == AddResult.UPDATED }
    val kept = results.count { it == AddResult.ALREADY_HERE }
    val failed = results.count { it == null }
    if (failed == results.size) return "No GPX track with times found"
    return listOfNotNull(
        "Imported $added".takeIf { added > 0 },
        "$updated updated".takeIf { updated > 0 },
        "$kept already here".takeIf { kept > 0 },
        "$failed could not be read".takeIf { failed > 0 },
    ).joinToString(", ")
}
