package app.meel.feature.activities

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityFile
import app.meel.core.data.ActivityRepository
import app.meel.core.data.AddResult
import app.meel.core.data.FileActivity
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
        // Null for a file that could not be read. One file can hold several activities.
        val results = files.flatMap { uri ->
            try {
                checkNotNull(context.contentResolver.openInputStream(uri)).use(ActivityFile::read).map { read ->
                    when (read) {
                        is FileActivity.Found -> Imported.Saved(repository.add(read.activity, read.points))
                        FileActivity.OtherSport -> Imported.OtherSport
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // any broken file counts as not imported
                Log.w("LogViewModel", "Import failed: ${e.javaClass.simpleName}") // the message could quote the file
                listOf(null)
            }
        }
        message.value = summary(context.resources, results)
        isImporting.value = false
    }
}

/** How an import went, null standing for a file that could not be read. */
internal fun summary(resources: Resources, results: List<Imported?>): String {
    val saved = results.filterIsInstance<Imported.Saved>().map { it.result }
    val added = saved.count { it == AddResult.ADDED }
    val updated = saved.count { it == AddResult.UPDATED }
    val kept = saved.count { it == AddResult.ALREADY_HERE }
    val other = results.count { it == Imported.OtherSport }
    val failed = results.count { it == null }
    if (failed == results.size) return resources.getString(R.string.import_nothing_found)
    if (other == results.size) return resources.getString(R.string.import_other_sports_only)
    fun part(text: Int, count: Int) = if (count > 0) resources.getQuantityString(text, count, count) else null
    return listOfNotNull(
        part(R.plurals.import_added, added),
        part(R.plurals.import_updated, updated),
        part(R.plurals.import_already_here, kept),
        part(R.plurals.import_other_sport, other),
        part(R.plurals.import_unreadable, failed),
    ).joinToString(", ")
}

/** What became of one activity of a picked file. */
internal sealed interface Imported {
    class Saved(val result: AddResult) : Imported

    data object OtherSport : Imported
}
