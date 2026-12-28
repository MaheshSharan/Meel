package app.meel.core.selfupdate

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private const val TAG = "Update"

/** Android's reports about a running install. Success needs none: the app is replaced. */
@AndroidEntryPoint
class InstallReceiver : BroadcastReceiver() {
    @Inject lateinit var updater: Updater

    override fun onReceive(context: Context, intent: Intent) {
        val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> confirm(session, intent)
            PackageInstaller.STATUS_FAILURE_ABORTED -> updater.onInstallEnded(session, null)
            else -> {
                Log.w(TAG, "Install failed with status $status")
                updater.onInstallEnded(session, failureText(status))
            }
        }
    }

    private fun confirm(session: Int, intent: Intent) {
        val question = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        if (question == null) {
            Log.w(TAG, "Android sent no confirmation screen")
            updater.onInstallEnded(session, "Android could not start the install.")
        } else {
            updater.onConfirmationNeeded(session, question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun failureText(status: Int) = when (status) {
        PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough free space to install."
        PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
            "This version cannot replace yours. Back up your data before reinstalling."
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "Your phone blocked the install."
        else -> "The update could not be installed."
    }
}
