package app.meel.core.data

import android.content.Context
import app.meel.core.security.DatabaseKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal const val DATABASE_NAME = "meel.db"

/**
 * For a phone that lost the key to the database. Ask [isNeeded] before anything opens the database, which would
 * fail, so nothing that leads to it may be injected eagerly where this has to work.
 */
@Singleton
class DatabaseRecovery @Inject constructor(@ApplicationContext private val context: Context, private val key: DatabaseKey) {
    val isNeeded get() = key.isLost(context.getDatabasePath(DATABASE_NAME).exists())

    /** Deletes what can no longer be read, so the app begins as new. */
    fun startOver() {
        context.deleteDatabase(DATABASE_NAME)
        key.forget()
    }
}
