package app.meel.core.model

import kotlinx.serialization.Serializable

enum class Units(val splitM: Double) { METRIC(1_000.0), IMPERIAL(1_609.344) }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The one person using this phone, with their settings. */
@Serializable
data class Profile(
    val createdAtMillis: Long,
    val name: String,
    /** Set when a Google account is linked. */
    val email: String? = null,
    val passwordHash: String? = null,
    /** Hashes of unused recovery codes, separated by spaces. */
    val recoveryHashes: String = "",
    val isSignedIn: Boolean = true,
    val isSetUp: Boolean = false,
    val failedLogins: Int = 0,
    val lockedUntilMillis: Long = 0,
    val hasAppLock: Boolean = false,
    val weightKg: Float? = null,
    val units: Units = Units.METRIC,
    val stepGoal: Int = 8_000,
    val weeklyGoalM: Double = 20_000.0,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hasVoice: Boolean = true,
    val hasAutoPause: Boolean = true,
    val keepsScreenOn: Boolean = true,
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
