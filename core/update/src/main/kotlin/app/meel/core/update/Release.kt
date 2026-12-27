package app.meel.core.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A published version with an installable file. */
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
)

@Serializable
private class ReleaseJson(
    @SerialName("tag_name") val tag: String,
    val body: String? = null,
    val assets: List<AssetJson> = emptyList(),
)

@Serializable
private class AssetJson(
    val name: String,
    val size: Long,
    val digest: String? = null,
    @SerialName("browser_download_url") val url: String,
)

private val json = Json { ignoreUnknownKeys = true }
private val checksum = Regex("sha256:([0-9a-f]{64})")

// Added by GitHub below the changelog. It lists commits, which mean little on a phone.
private val generatedNotes = Regex("(?m)^(## What's Changed|\\*\\*Full Changelog\\*\\*).*")

/**
 * Reads GitHub's answer for a release. Null when it holds nothing that can be installed safely:
 * no APK, no checksum, an address that is not https or a size out of bounds.
 *
 * @throws IllegalArgumentException when the text is not a release.
 */
internal fun parseRelease(text: String): Release? {
    val release = json.decodeFromString<ReleaseJson>(text)
    val apk = release.assets.firstOrNull { it.name.endsWith(".apk") } ?: return null
    val sha256 = apk.digest?.let { checksum.matchEntire(it) }?.groupValues?.get(1) ?: return null
    if (!apk.url.startsWith("https://") || apk.size !in 1..MAX_APK_BYTES) return null
    val body = release.body.orEmpty().replace("\r\n", "\n")
    val end = generatedNotes.find(body)?.range?.first ?: body.length
    return Release(release.tag.removePrefix("v"), body.substring(0, end).trim(), apk.url, apk.size, sha256)
}

internal const val MAX_APK_BYTES = 300L * 1024 * 1024
