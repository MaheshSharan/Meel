package app.meel.feature.activities

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.abs

/** The receiving app reads an export after Meel has handed it over, so it cannot go at once. */
private const val KEEP_MILLIS = 60 * 60 * 1_000L

private val Context.exports get() = File(cacheDir, "shared")

internal fun sharedFile(context: Context, name: String): File {
    clearOldExports(context)
    return File(context.exports.apply { mkdirs() }, name)
}

/** Removes shared pictures and GPX files that have had time to be read. They are not encrypted. */
fun clearOldExports(context: Context) = deleteStale(context.exports, System.currentTimeMillis())

/** A time far in the future counts as old too: the phone's clock was set back since. */
internal fun deleteStale(folder: File, now: Long) {
    folder.listFiles()?.filter { abs(now - it.lastModified()) > KEEP_MILLIS }?.forEach { it.delete() }
}

internal fun Context.share(file: File, type: String) {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(send, null))
}
