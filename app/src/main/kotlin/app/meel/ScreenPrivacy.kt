package app.meel

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/**
 * Keeps what Meel shows out of the recent apps list. Android 13 can do that alone; screenshots are only
 * blocked, on any version, while [isLocked], that is while the app lock is on.
 */
internal fun Activity.keepPrivate(isLocked: Boolean) {
    if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
    if (isLocked) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
