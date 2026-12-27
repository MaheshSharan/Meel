package app.meel.core.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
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

private const val TAG = "BackupTasks"

/** How saving or restoring a backup ended. */
enum class BackupResult { SAVED, SAVE_FAILED, RESTORED, RESTORE_FAILED, STILL_RECORDING }

data class BackupWork(val isRunning: Boolean = false, val result: BackupResult? = null)

/** Saves and restores backups. It outlives the screens, so leaving a page or locking the app stops neither. */
@Singleton
class BackupTasks @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val backup: Backup,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutable = MutableStateFlow(BackupWork())
    val state = mutable.asStateFlow()

    /** [target] is the file Android's picker just made or chose. */
    fun save(target: Uri, password: String) = run(BackupResult.SAVE_FAILED) {
        val resolver = context.contentResolver
        fillFile(
            previous = checkNotNull(resolver.openInputStream(target)).use { it.readAtMost(memoryLimit()) },
            content = { backup.create(password) },
            write = { bytes -> checkNotNull(resolver.openOutputStream(target, "wt")).use { it.write(bytes) } },
            delete = { DocumentsContract.deleteDocument(resolver, target) },
        )
        BackupResult.SAVED
    }

    fun restore(opened: OpenedBackup) = run(BackupResult.RESTORE_FAILED) {
        try {
            backup.restore(opened)
            BackupResult.RESTORED
        } catch (_: RecordingInProgressException) {
            BackupResult.STILL_RECORDING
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
 * Writes [content] to a file that held [previous]. When that fails, an earlier backup is put back,
 * and a file that was new is removed, so no empty or half file stays behind.
 */
internal inline fun fillFile(previous: ByteArray, content: () -> ByteArray, write: (ByteArray) -> Unit, delete: () -> Unit) {
    var isTouched = false
    var isWritten = false
    try {
        val bytes = content()
        isTouched = true
        write(bytes)
        isWritten = true
    } finally {
        if (!isWritten) {
            if (previous.isEmpty()) delete() else if (isTouched) write(previous)
        }
    }
}
