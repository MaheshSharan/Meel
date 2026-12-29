package app.meel.core.selfupdate

import app.meel.core.update.Release
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

private const val LATEST = "https://api.github.com/repos/MaheshSharan/Meel/releases/latest"
private const val CONNECT_TIMEOUT_MILLIS = 10_000
private const val READ_TIMEOUT_MILLIS = 20_000
private const val MAX_ANSWER_CHARS = 512 * 1024
private const val BUFFER_BYTES = 64 * 1024

/** Talks to GitHub. Nothing about the person or the phone is sent. */
internal class ReleaseClient @Inject constructor() {
    /** The newest release, or null when there is none that can be installed. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runInterruptible {
            open(LATEST).use { connection ->
                // GitHub answers 404 until the first release is published.
                if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return@use null
                parseRelease(connection.body().bufferedReader().use { it.readBounded() })
            }
        }
    }

    /** Writes the APK to [target] and throws unless it is exactly the published file. */
    suspend fun download(release: Release, target: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        var written = 0L
        open(release.apkUrl).use { connection ->
            connection.body().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var percent = 0
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        coroutineContext.ensureActive()
                        if (count < 0) break
                        written += count
                        if (written > release.sizeBytes) throw IOException("Download is larger than published")
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        val now = (written * 100 / release.sizeBytes).toInt()
                        if (now != percent) {
                            percent = now
                            onProgress(now / 100f)
                        }
                    }
                }
            }
        }
        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (written != release.sizeBytes || sha256 != release.sha256) throw IOException("Download does not match the release")
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT_MILLIS
        readTimeout = READ_TIMEOUT_MILLIS
        setRequestProperty("User-Agent", "Meel")
    }

    private fun HttpURLConnection.body(): InputStream {
        if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP $responseCode")
        return inputStream
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T = try {
        block(this)
    } finally {
        disconnect()
    }

    private fun java.io.Reader.readBounded(): String {
        val text = StringBuilder()
        val buffer = CharArray(8 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return text.toString()
            text.append(buffer, 0, count)
            if (text.length > MAX_ANSWER_CHARS) throw IOException("Answer is too large")
        }
    }
}
