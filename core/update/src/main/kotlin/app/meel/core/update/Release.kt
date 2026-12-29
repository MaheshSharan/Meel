package app.meel.core.update

/** A published version with an installable file. */
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
)
