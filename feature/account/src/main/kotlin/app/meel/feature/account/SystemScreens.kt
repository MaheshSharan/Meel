package app.meel.feature.account

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

private const val TAG = "SystemScreens"

/** Opens the first of [screens] this phone has. Some phones lack one, or keep it closed to other apps. */
internal fun Context.openScreen(vararg screens: Intent) {
    for (screen in screens) {
        try {
            startActivity(screen)
            return
        } catch (e: ActivityNotFoundException) {
            Log.i(TAG, "No such screen: ${e.javaClass.simpleName}")
        } catch (e: SecurityException) {
            Log.i(TAG, "Screen not open to other apps: ${e.javaClass.simpleName}")
        }
    }
    Toast.makeText(this, "This phone cannot open that page", Toast.LENGTH_LONG).show()
}
