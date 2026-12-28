package app.meel.feature.activities

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.meel.core.data.Account
import app.meel.core.data.ActivityRepository
import app.meel.core.data.ActivityFile
import app.meel.core.data.FileActivity
import app.meel.core.design.ConfirmDialog
import app.meel.core.model.Activity
import app.meel.core.model.Format
import app.meel.core.model.Units
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** More files than this at once are not looked at. */
private const val MOST_FILES = 50

/** How many are named in the question. */
private const val MOST_NAMED = 3

/** The files another app handed over, after a first look at what they hold. */
class Incoming(val files: List<Uri>, val readable: List<Uri>, val activities: List<Activity>, val units: Units)

@HiltViewModel
class IncomingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: Account,
    private val repository: ActivityRepository,
) : ViewModel() {
    val found = MutableStateFlow<Incoming?>(null)

    /** What to tell once it is over, also when nothing could be read. */
    val outcome = MutableStateFlow<String?>(null)
    private var looked: List<Uri>? = null

    fun look(files: List<Uri>) {
        if (files == looked) return
        looked = files
        found.value = null
        viewModelScope.launch {
            val units = account.profile.first()?.units ?: Units.METRIC
            val read = files.take(MOST_FILES).map { it to read(it) }
            // A later hand-over has taken this one's place.
            if (looked != files) return@launch
            val readable = read.filter { (_, inside) -> inside.orEmpty().any { it is FileActivity.Found } }
            val activities = readable.flatMap { (_, inside) -> inside.orEmpty().filterIsInstance<FileActivity.Found>().map { it.activity } }
            // With nothing to ask about, say why: unreadable, or another sport.
            if (activities.isEmpty()) outcome.value = summary(context.resources, read.flatMap { (_, inside) -> inside?.map { Imported.OtherSport } ?: listOf(null) })
            else found.value = Incoming(files, readable.map { it.first }, activities, units)
        }
    }

    fun import() {
        val incoming = found.value ?: return
        found.value = null
        viewModelScope.launch {
            // Read again, as keeping every point of every file while asking could take much memory.
            outcome.value = summary(
                context.resources,
                incoming.readable.flatMap { uri ->
                    read(uri)?.map {
                        when (it) {
                            is FileActivity.Found -> Imported.Saved(repository.add(it.activity, it.points))
                            FileActivity.OtherSport -> Imported.OtherSport
                        }
                    } ?: listOf(null)
                },
            )
        }
    }

    fun finish() {
        looked = null
        found.value = null
        outcome.value = null
    }

    private suspend fun read(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            checkNotNull(context.contentResolver.openInputStream(uri)).use(ActivityFile::read)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // any broken file counts as not readable
            Log.w("IncomingFiles", "File not read: ${e.javaClass.simpleName}") // the message could quote the file
            null
        }
    }
}

/** Asks before anything from another app is saved. [onDone] is called once the files are dealt with. */
@Composable
fun IncomingFiles(files: List<Uri>, onDone: () -> Unit, model: IncomingViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val found by model.found.collectAsStateWithLifecycle()
    val outcome by model.outcome.collectAsStateWithLifecycle()
    LaunchedEffect(files) { model.look(files) }
    LaunchedEffect(outcome) {
        val text = outcome ?: return@LaunchedEffect
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
        model.finish()
        onDone()
    }
    val incoming = found?.takeIf { it.files == files } ?: return
    val count = incoming.activities.size
    val named = incoming.activities.take(MOST_NAMED).map {
        stringResource(R.string.incoming_line, it.title, Format.date(it.date), Format.distance(it.distanceM, incoming.units), Format.distanceUnit(incoming.units))
    }
    val unread = incoming.files.size - incoming.readable.size
    val text = listOfNotNull(
        named.joinToString("\n\n"),
        stringResource(R.string.incoming_more, count - MOST_NAMED).takeIf { count > MOST_NAMED },
        stringResource(R.string.incoming_unreadable, unread).takeIf { unread > 0 },
    ).joinToString("\n\n")
    ConfirmDialog(
        if (count == 1) stringResource(R.string.incoming_title_one) else stringResource(R.string.incoming_title_many, count),
        text, stringResource(R.string.incoming_confirm), onConfirm = { model.import() }, onDismiss = {},
        onDeny = { model.finish(); onDone() }, isDanger = false, onLeave = { model.finish(); onDone() },
    )
}
