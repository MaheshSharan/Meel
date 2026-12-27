package app.meel.core.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import app.meel.core.security.Passwords
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "BackupTasks"
private const val OPENED = "opened"
private const val MARK_BYTES = 16

/** How saving or restoring a backup ended. */
enum class BackupResult { SAVED, SAVE_FAILED, RESTORED, RESTORE_FAILED, STILL_RECORDING }

data class BackupWork(val isRunning: Boolean = false, val result: BackupResult? = null)

/** Saves and restores backups. It outlives the screens, so leaving a page or locking the app stops neither. */
@Singleton
class BackupTasks @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val backup: Backup,
    private val passwords: Passwords,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutable = MutableStateFlow(BackupWork())
    val state = mutable.asStateFlow()

    /** [target] is the file Android's picker just made or chose. */
    fun save(target: Uri, password: String) = run(BackupResult.SAVE_FAILED) {
        val resolver = context.contentResolver
        val previous = scratch("previous")
        val made = scratch("made")
        try {
            checkNotNull(resolver.openInputStream(target)).use { input -> previous.outputStream().use(input::copyTo) }
            fillFile(
                previous = previous.takeIf { it.length() > 0 },
                // Made completely before the target is touched.
                content = { made.also { file -> file.outputStream().use { backup.create(password, it) } } },
                write = { file -> checkNotNull(resolver.openOutputStream(target, "wt")).use { output -> file.inputStream().use { it.copyTo(output) } } },
                delete = { DocumentsContract.deleteDocument(resolver, target) },
            )
        } finally {
            previous.delete()
            made.delete()
        }
        BackupResult.SAVED
    }

    /**
     * Copies [source] aside, so that what is shown is what gets restored, and reads it.
     * Throws what [Backup.open] does.
     */
    suspend fun open(source: Uri, password: String): OpenedBackup = withContext(Dispatchers.IO) {
        val copy = scratch(OPENED)
        var isOpen = false
        try {
            BufferedInputStream(checkNotNull(context.contentResolver.openInputStream(source))).use { input ->
                input.mark(MARK_BYTES)
                val head = ByteArray(MARK_BYTES).also { input.read(it) }
                // A video picked by mistake is not worth copying.
                require(passwords.isSealed(head)) { "Not a Meel backup" }
                input.reset()
                copy.outputStream().use(input::copyTo)
            }
            backup.open(copy, password).also { isOpen = true }
        } finally {
            if (!isOpen) copy.delete()
        }
    }

    /** Removes the copy of a backup that will not be restored. */
    fun discard() {
        scratch(OPENED).delete()
    }

    private fun scratch(name: String) = File(File(context.cacheDir, "backup").apply { mkdirs() }, name)

    fun restore(opened: OpenedBackup) = run(BackupResult.RESTORE_FAILED) {
        try {
            backup.restore(opened)
            BackupResult.RESTORED
        } catch (_: RecordingInProgressException) {
            BackupResult.STILL_RECORDING
        } finally {
            discard()
        }
    }

    /** Forgets how the last task ended, once it has been shown. */
    fun resultSeen() = mutable.update { if (it.isRunning) it else BackupWork() }

    /** One task at a time. */
    private fun run(failure: BackupResult, task: suspend () -> BackupResult) {
        if (mutable.value.isRunning) return
        mutable.value = BackupWork(isRunning = true)
        scope.launch {
            val result = try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // any storage trouble
                Log.w(TAG, "Backup work failed: ${e.javaClass.simpleName}")
                failure
            }
            mutable.value = BackupWork(result = result)
        }
    }
}

/**
 * Puts [content] into a file that held [previous], null when it was empty. When that fails, an earlier backup
 * is put back, and a file that was new is removed, so no empty or half file stays behind.
 */
internal inline fun fillFile(previous: File?, content: () -> File, write: (File) -> Unit, delete: () -> Unit) {
    var isTouched = false
    var isWritten = false
    try {
        val made = content()
        isTouched = true
        write(made)
        isWritten = true
    } finally {
        if (!isWritten) {
            if (previous == null) delete() else if (isTouched) write(previous)
        }
    }
}
