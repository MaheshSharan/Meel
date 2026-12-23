package app.meel.core.sensors

import android.content.Context
import android.util.Log
import java.io.File
import java.time.LocalDateTime

/** Field test only: a plain text trail of background events. Holds no positions. Goes away once the step source is chosen. */
object FieldLog {
    fun file(context: Context) = File(context.getExternalFilesDir(null), "field.log")

    @Synchronized
    fun add(context: Context, line: String) {
        Log.i("Meel", line)
        file(context).appendText("${LocalDateTime.now()} $line\n")
    }
}
