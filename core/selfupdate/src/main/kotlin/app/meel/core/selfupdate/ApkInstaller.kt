package app.meel.core.selfupdate

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val BUFFER_BYTES = 64 * 1024

/** Hands an APK to Android, which checks its signature and asks the person before replacing the app. */
internal class ApkInstaller @Inject constructor(@ApplicationContext private val context: Context) {
    fun isAllowed() = context.packageManager.canRequestPackageInstalls()

    /** The system page where installing from Meel is switched on. False on a phone without it. */
    fun openPermissionSettings(): Boolean {
        val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
        return try {
            context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("Update", "No page for allowing installs: ${e.javaClass.simpleName}")
            false
        }
    }

    /** False for a file that would install beside this app instead of over it. */
    fun isSameApp(apk: File) =
        context.packageManager.getPackageArchiveInfo(apk.path, 0)?.packageName == context.packageName

    /**
     * The outcome arrives at [InstallReceiver]. [onSession] names the install before Android can
     * report on it, so it can be told apart from older ones and abandoned.
     */
    suspend fun install(apk: File, onSession: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
        }
        val id = installer.createSession(params)
        onSession(id)
        var isCommitted = false
        try {
            installer.openSession(id).use { session ->
                session.openWrite("meel.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                    session.fsync(output)
                }
                val report = Intent(context, InstallReceiver::class.java)
                // Mutable, because Android adds the result to it.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                ensureActive()
                session.commit(PendingIntent.getBroadcast(context, id, report, flags).intentSender)
                isCommitted = true
            }
        } finally {
            if (!isCommitted) abandon(id)
        }
    }

    /** Also stops an install that is waiting for the person's answer. */
    fun abandon(id: Int) {
        try {
            context.packageManager.packageInstaller.abandonSession(id)
        } catch (e: SecurityException) { // finished or abandoned already
            Log.i("Update", "No install to abandon: ${e.javaClass.simpleName}")
        }
    }
}
