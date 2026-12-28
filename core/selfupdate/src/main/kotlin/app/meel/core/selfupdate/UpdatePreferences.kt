package app.meel.core.selfupdate

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

private const val AUTOMATIC = "automatic"
private const val CHECKED_AT = "checkedAt"

/** Settings of this install, deliberately outside backups. */
internal class UpdatePreferences @Inject constructor(@ApplicationContext context: Context) {
    private val stored by lazy { context.getSharedPreferences("updates", Context.MODE_PRIVATE) }

    var isAutomatic: Boolean
        get() = stored.getBoolean(AUTOMATIC, true)
        set(value) = stored.edit { putBoolean(AUTOMATIC, value) }

    var checkedAtMillis: Long
        get() = stored.getLong(CHECKED_AT, 0)
        set(value) = stored.edit { putLong(CHECKED_AT, value) }
}
