package app.meel.core.model

import kotlinx.serialization.Serializable

enum class Units(val splitM: Double) { METRIC(1_000.0), IMPERIAL(1_609.344) }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class MapSource { OPEN, GOOGLE }

/** What the ground looks like, on either map source. */
enum class MapLook(val label: String) { STANDARD("Standard"), SATELLITE("Satellite"), TERRAIN("Terrain") }

/** The one person using this phone, with their settings. */
@Serializable
data class Profile(
    val createdAtMillis: Long,
    val name: String,
    /** Number of the chosen picture, from 1. 0 shows the first letter of the name. */
    val avatar: Int = 0,
    /** Set when a Google account is linked. */
    val email: String? = null,
    val passwordHash: String? = null,
    /** Hashes of unused recovery codes, separated by spaces. */
    val recoveryHashes: String = "",
    /** Set until the person says the codes are saved. The codes themselves are never stored. */
    val hasUnconfirmedCodes: Boolean = false,
    val isSignedIn: Boolean = true,
    val isSetUp: Boolean = false,
    val failedLogins: Int = 0,
    /** End of the wait after wrong tries, in time since the phone started. */
    val lockedUntilMillis: Long = 0,
    val hasAppLock: Boolean = false,
    val weightKg: Float? = null,
    val units: Units = Units.METRIC,
    val stepGoal: Int = 8_000,
    val weeklyGoalM: Double = 20_000.0,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hasVoice: Boolean = true,
    val hasAutoPause: Boolean = false,
    /** Adds a lap by itself at every kilometre or mile. */
    val hasAutoLap: Boolean = false,
    val keepsScreenOn: Boolean = true,
    val mapSource: MapSource = MapSource.OPEN,
    val mapLook: MapLook = MapLook.STANDARD,
    /** The person's own key for Google's map tiles. */
    val googleMapsKey: String? = null,
    /** The person's own ArcGIS key for sharp satellite pictures. */
    val esriKey: String? = null,
    /** Bluetooth address of the heart rate sensor. Null, the default, keeps Bluetooth unused. */
    val heartSensor: String? = null,
    val heartSensorName: String? = null,
    /** Beats per minute. Heart rate zones are shares of it, and without it there are none. */
    val maxHeartRate: Int? = null,
)

/** A place whose surroundings are cut from shared images and exported files. */
@Serializable
data class PrivacyZone(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusM: Int,
)
