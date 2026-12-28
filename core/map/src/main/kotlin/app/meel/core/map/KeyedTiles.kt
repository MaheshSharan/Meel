package app.meel.core.map

import android.content.Context
import android.util.Log
import org.maplibre.android.MapLibre
import org.maplibre.android.offline.OfflineManager
import java.security.MessageDigest

private const val TAG = "KeyedTiles"
private const val PREFS = "map_cache"
private const val KEYS = "keys"

/**
 * The map's cache is not encrypted and holds picture addresses with the person's key in them, so it is emptied once a
 * key is removed or replaced, however that happened. Saved offline areas use no key and stay.
 */
class KeyedTiles(context: Context) {
    private val context = context.applicationContext
    private val seen = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Call on the main thread with the keys in use, each time they change. */
    fun keysAre(keys: List<String>) {
        val now = keys.map(::fingerprint).toSet()
        val before = seen.getStringSet(KEYS, null)
        if (!mayHoldDroppedKey(before, now)) return remember(now)
        MapLibre.getInstance(context)
        OfflineManager.getInstance(context).clearAmbientCache(object : OfflineManager.FileSourceCallback {
            override fun onSuccess() = remember(now)

            // What was seen before stays noted, so the next start tries again.
            override fun onError(message: String) {
                Log.w(TAG, "Map cache was not cleared")
            }
        })
    }

    private fun remember(now: Set<String>) = seen.edit().putStringSet(KEYS, now).apply()

    private fun fingerprint(key: String) =
        MessageDigest.getInstance("SHA-256").digest(key.encodeToByteArray()).joinToString("") { "%02x".format(it) }
}

/** With nothing noted yet, the cache may hold keys that were removed before anyone kept track. */
internal fun mayHoldDroppedKey(before: Set<String>?, now: Set<String>) = before == null || !now.containsAll(before)
