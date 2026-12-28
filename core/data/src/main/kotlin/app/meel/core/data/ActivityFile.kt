package app.meel.core.data

import android.util.Xml
import app.meel.core.model.Activity
import app.meel.core.model.TrackPoint
import java.io.BufferedInputStream
import java.io.InputStream

/** What a file calls its activity. [UNNAMED] is a file's "other" or "generic", [FOREIGN] a sport Meel does not keep. */
internal enum class Sport { RUN, WALK, UNNAMED, FOREIGN }

/** One activity found in an imported file. */
sealed interface FileActivity {
    class Found(val activity: Activity, val points: List<TrackPoint>) : FileActivity

    /** Cycling, swimming or another sport that is neither a run nor a walk. */
    data object OtherSport : FileActivity
}

/** Reads a GPX, TCX or FIT file, told apart by what is in it, since a picked file may have any name. */
object ActivityFile {
    private const val HEAD_BYTES = 4_096

    /** Throws when the file holds no activity that can be read. */
    fun read(input: InputStream): List<FileActivity> {
        val file = BufferedInputStream(input)
        val head = head(file)
        return when {
            Fit.isFit(head) -> listOf(Fit.read(file))
            "TrainingCenterDatabase" in head.decodeToString() -> Tcx.read(Xml.newPullParser().apply { setInput(file, null) })
            else -> Gpx.read(file).let { (activity, points) -> listOf(FileActivity.Found(activity, points)) }
        }
    }

    /** The first bytes, after which the file is read from the start again. */
    private fun head(file: BufferedInputStream): ByteArray {
        file.mark(HEAD_BYTES)
        val head = ByteArray(HEAD_BYTES)
        var size = 0
        while (size < head.size) {
            val more = file.read(head, size, head.size - size)
            if (more < 0) break
            size += more
        }
        file.reset()
        return head.copyOf(size)
    }
}
