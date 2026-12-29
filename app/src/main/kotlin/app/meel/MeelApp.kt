package app.meel

import android.app.Application
import app.meel.core.data.BackupTasks
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MeelApp : Application() {
    /** Made with the process, so what a killed backup left is cleared at once. */
    @Inject lateinit var backups: BackupTasks
}
