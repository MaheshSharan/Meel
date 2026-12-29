package app.meel.core.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.StringRes
import app.meel.core.security.Passwords
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "BackupTasks"
private const val OPENED = "opened"
private const val PREVIOUS = "previous"
private const val TARGET = "target"
private const val MARK_BYTES = 16
private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/** How saving or restoring a backup ended. */
enum class BackupResult { SAVED, SAVE_FAILED, RESTORED, RESTORE_FAILED, STILL_RECORDING }

/** What a backup task is busy with. */
enum class BackupStep(@StringRes val label: Int) {
    PACKING(R.string.backup_packing),
    WRITING(R.string.backup_writing),
    COPYING(R.string.backup_copying),
    CHECKING(R.string.backup_checking),
    RESTORING(R.string.backup_restoring),
}

/** [percent] of the [step] that is running, null while that cannot be told. */
data class BackupWork(val step: BackupStep? = null, val percent: Int? = null, val result: BackupResult? = null) {
    val isRunning get() = step != null
}

/**
 * Saves and restores backups. It outlives the screens, so leaving a page or locking the app stops neither,
 * and [BackupService] keeps Android from ending the process meanwhile. Made when the process starts, to clear
 * what a killed one left.
 */
@Singleton
class BackupTasks @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val backup: Lazy<Backup>,
    private val passwords: Passwords,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutable = MutableStateFlow(BackupWork())
    val state = mutable.asStateFlow()

    /** Held by whoever is using the copies. Locked from the start until the old ones are cleared. */
    private val files = Mutex(locked = true)

    /** A copy of the backup that is being looked at. */
    private val cache get() = File(context.cacheDir, "backup")

    /** Not in the cache: what a file held before has to outlast a killed process. */
    private val unfinishedSaves get() = File(context.noBackupFilesDir, "unfinished-save")

    init {
        scope.launch {
            try {
                finishCutOffSaves()
                cache.deleteRecursively()
            } finally {
                files.unlock()
            }
        }
    }

    /** [target] is the file Android's picker just made or chose. */
    fun save(target: Uri, password: String) = run(BackupStep.PACKING, BackupResult.SAVE_FAILED) {
        val resolver = context.contentResolver
        finishCutOffSaves()
        val made = scratch("made")
        try {
            saveKeeping(
                unfinishedSaves,
                target.toString(),
                read = { previous ->
                    checkNotNull(resolver.openInputStream(target)).use { input -> previous.outputStream().use(input::copyTo) }
                    try {
                        // Lets a later start reach the file, should putting it back have to wait.
                        resolver.takePersistableUriPermission(target, ACCESS)
                    } catch (_: SecurityException) {
                        Log.w(TAG, "No lasting access to the backup file")
                    }
                },
                content = {
                    made.also { file ->
                        file.outputStream().use { output -> backup.get().create(password, output) { show(BackupStep.PACKING, it) } }
                    }
                },
                write = { file -> write(target, file) { show(BackupStep.WRITING, it) } },
                delete = { delete(target) },
                done = { release(target) },
            )
        } finally {
            made.delete()
        }
        BackupResult.SAVED
    }

    /**
     * Copies [source] aside, so that what is shown is what gets restored, and reads it. Cancel to give it up.
     * Throws what [Backup.open] does.
     */
    suspend fun open(source: Uri, password: String): OpenedBackup = files.withLock {
        val copy = scratch(OPENED)
        var isOpen = false
        try {
            begin(BackupStep.COPYING)
            val opened = withContext(Dispatchers.IO) {
                BufferedInputStream(checkNotNull(context.contentResolver.openInputStream(source))).use { input ->
                    input.mark(MARK_BYTES)
                    val head = ByteArray(MARK_BYTES).also { input.read(it) }
                    // A video picked by mistake is not worth copying.
                    require(passwords.isSealed(head)) { "Not a Meel backup" }
                    input.reset()
                    val counted = CountedStream(input, sizeOf(source)) {
                        ensureActive()
                        show(BackupStep.COPYING, it)
                    }
                    copy.outputStream().use(counted::copyTo)
                }
                // Making the key takes a moment with nothing to count.
                show(BackupStep.CHECKING, null)
                backup.get().open(copy, password) {
                    ensureActive()
                    show(BackupStep.CHECKING, it)
                }
            }
            isOpen = true
            opened
        } finally {
            if (!isOpen) copy.delete()
            mutable.value = BackupWork()
        }
    }

    /** Removes the copy of a backup that will not be restored. One that is being restored stays until that is over. */
    fun discard() {
        if (mutable.value.step != BackupStep.RESTORING) File(cache, OPENED).delete()
    }

    fun restore(opened: OpenedBackup) = run(BackupStep.RESTORING, BackupResult.RESTORE_FAILED) {
        try {
            backup.get().restore(opened) { show(BackupStep.RESTORING, it) }
            BackupResult.RESTORED
        } catch (_: RecordingInProgressException) {
            BackupResult.STILL_RECORDING
        } finally {
            File(cache, OPENED).delete()
        }
    }

    /** Forgets how the last task ended, once it has been shown. */
    fun resultSeen() = mutable.update { if (it.isRunning) it else BackupWork() }

    /** One task at a time. */
    private fun run(step: BackupStep, failure: BackupResult, task: suspend () -> BackupResult) {
        if (mutable.value.isRunning) return
        begin(step)
        scope.launch {
            val result = files.withLock {
                try {
                    task()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) { // any storage trouble
                    Log.w(TAG, "Backup work failed: ${e.javaClass.simpleName}")
                    failure
                }
            }
            mutable.value = BackupWork(result = result)
        }
    }

    private fun begin(step: BackupStep) {
        mutable.value = BackupWork(step)
        BackupService.start(context)
    }

    private fun show(step: BackupStep, share: Float?) {
        mutable.value = BackupWork(step, share?.let { (it * 100).toInt() })
    }

    private fun scratch(name: String) = File(cache.apply { mkdirs() }, name)

    private fun sizeOf(source: Uri): Long = context.contentResolver.query(source, arrayOf(OpenableColumns.SIZE), null, null, null)
        ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null } ?: 0

    private fun write(target: Uri, file: File, onShare: OnShare) {
        checkNotNull(context.contentResolver.openOutputStream(target, "wt")).use { output ->
            CountedStream(file.inputStream(), file.length(), onShare).use { it.copyTo(output) }
        }
    }

    private fun delete(target: Uri) {
        if (!DocumentsContract.deleteDocument(context.contentResolver, target)) throw IOException("Not deleted")
    }

    private fun finishCutOffSaves() = finishCutOffSaves(
        unfinishedSaves,
        write = { target, previous -> write(Uri.parse(target), previous) {} },
        delete = { delete(Uri.parse(it)) },
        done = { release(Uri.parse(it)) },
    )

    private fun release(target: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(target, ACCESS)
        } catch (_: SecurityException) {
            Log.w(TAG, "No lasting access to give back")
        }
    }
}

/**
 * Fills [target] by way of [fillFile], with what it held kept in a folder of its own under [root] until the file
 * is good again. The folder stays when neither writing nor undoing worked, for [finishCutOffSaves] to retry, and
 * a later save of the same file carries on with that copy, since what the file holds by then is not to be kept.
 * [read] copies the target aside and [done] is told once nothing is kept for it any more.
 */
internal suspend fun saveKeeping(
    root: File,
    target: String,
    read: (into: File) -> Unit,
    content: suspend () -> File,
    write: (File) -> Unit,
    delete: () -> Unit,
    done: () -> Unit,
) {
    val folder = root.listFiles()?.firstOrNull { File(it, TARGET).run { exists() && readText() == target } }
        ?: File(root, UUID.randomUUID().toString())
    val note = File(folder, TARGET)
    fun mark() {
        val part = File(folder, "$TARGET.part")
        part.writeText(target)
        check(part.renameTo(note) || note.exists()) { "Could not note the save" }
    }
    try {
        folder.mkdirs()
        val previous = File(folder, PREVIOUS)
        if (!note.exists()) read(previous)
        val isNew = previous.length() == 0L
        // A new file is to be removed from here on, an earlier backup only once it gets written over.
        if (isNew) mark()
        fillFile(
            previous = previous.takeUnless { isNew },
            content = { content() },
            write = { file ->
                if (!isNew) mark()
                write(file)
            },
            delete = delete,
            settled = { note.delete() },
        )
    } finally {
        if (!note.exists()) {
            folder.deleteRecursively()
            done()
        }
    }
}

/** Retries every save under [root] that was cut off or could not be undone. */
internal fun finishCutOffSaves(
    root: File,
    write: (target: String, previous: File) -> Unit,
    delete: (target: String) -> Unit,
    done: (target: String) -> Unit,
) {
    root.listFiles()?.forEach { folder ->
        val target = File(folder, TARGET).takeIf { it.exists() }?.readText()
        if (finishCutOffSave(folder, write, delete)) target?.let(done)
    }
}

/**
 * Puts the file of a save that was cut off back as it was: an earlier backup returns, a new file is removed.
 * [folder] holds what is needed and is deleted afterwards. It stays, and false is returned, while another try
 * may still work. An earlier backup is only given up when access to its file is gone for good.
 */
internal fun finishCutOffSave(folder: File, write: (target: String, previous: File) -> Unit, delete: (target: String) -> Unit): Boolean {
    val note = File(folder, TARGET)
    if (note.exists()) {
        val previous = File(folder, PREVIOUS)
        val hasCopy = previous.length() > 0
        try {
            if (hasCopy) write(note.readText(), previous) else delete(note.readText())
        } catch (e: SecurityException) {
            Log.w(TAG, "No access to the cut off backup any more: ${e.javaClass.simpleName}")
        } catch (e: Exception) {
            Log.w(TAG, "Could not undo a cut off backup: ${e.javaClass.simpleName}")
            // A new file that is not there needs no removing.
            if (hasCopy || e is IOException && e !is FileNotFoundException) return false
        }
    }
    folder.deleteRecursively()
    return true
}

/**
 * Puts [content] into a file that held [previous], null when it was empty. When that fails, an earlier backup
 * is put back, and a file that was new is removed, so no empty or half file stays behind.
 */
internal inline fun fillFile(
    previous: File?,
    content: () -> File,
    write: (File) -> Unit,
    delete: () -> Unit,
    /** Called as soon as the file is good again: written, put back or removed. */
    settled: () -> Unit = {},
) {
    var isTouched = false
    var isWritten = false
    try {
        val made = content()
        isTouched = true
        write(made)
        isWritten = true
        settled()
    } finally {
        if (!isWritten) {
            if (previous == null) {
                delete()
                settled()
            } else if (isTouched) {
                write(previous)
                settled()
            }
        }
    }
}
