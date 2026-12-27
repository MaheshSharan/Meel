package app.meel.core.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hands an APK to Android, which checks its signature and asks the person before replacing the app. */
internal class ApkInstaller @Inject constructor(@ApplicationContext private val context: Context) {
    fun isAllowed() = context.packageManager.canRequestPackageInstalls()

    /** The system page where installing from Meel is switched on. */
    fun openPermissionSettings() {
        val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
        context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** False for a file that would install beside this app instead of over it. */
    fun isSameApp(apk: File) =
        context.packageManager.getPackageArchiveInfo(apk.path, 0)?.packageName == context.packageName

    /** The outcome arrives at [InstallReceiver]. */
    suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
        }
        val id = installer.createSession(params)
        var isCommitted = false
        try {
            installer.openSession(id).use { session ->
                session.openWrite("meel.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                val report = Intent(context, InstallReceiver::class.java)
                // Mutable, because Android adds the result to it.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(context, id, report, flags).intentSender)
                isCommitted = true
            }
        } finally {
            if (!isCommitted) abandon(installer, id)
        }
    }

    private fun abandon(installer: PackageInstaller, id: Int) {
        try {
            installer.abandonSession(id)
        } catch (e: SecurityException) {
            throw IOException("Install session could not be closed", e)
        }
    }
}
