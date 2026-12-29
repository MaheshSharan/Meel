package app.meel.core.selfupdate

import app.meel.core.update.Release
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The download against a server on this computer, which answers one request. */
class DownloadTest {
    private val content = ByteArray(200_000) { (it % 251).toByte() }
    private val target = File.createTempFile("download", ".part")
    private val server = ServerSocket(0)

    @After
    fun close() {
        server.close()
        target.delete()
    }

    private fun serve(body: ByteArray, status: String = "200 OK") {
        thread(isDaemon = true) {
            server.accept().use { socket ->
                val request = socket.getInputStream().bufferedReader()
                while (!request.readLine().isNullOrEmpty()) Unit
                socket.getOutputStream().apply {
                    write("HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(body)
                    flush()
                }
            }
        }
    }

    private fun release(size: Long = content.size.toLong()) = Release(
        "1.2.0", "", "http://127.0.0.1:${server.localPort}/meel.apk", size,
        MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) },
    )

    private fun download(release: Release, onProgress: (Float) -> Unit = {}) =
        runBlocking { ReleaseClient().download(release, target, onProgress) }

    @Test
    fun `stores the published file and reports how far it is`() {
        serve(content)
        val shares = mutableListOf<Float>()
        download(release()) { shares += it }
        assertArrayEquals(content, target.readBytes())
        assertEquals(shares.sorted(), shares)
        assertEquals(1f, shares.last())
    }

    @Test
    fun `refuses a changed file`() {
        serve(content.copyOf().also { it[0] = 1 })
        assertThrows(IOException::class.java) { download(release()) }
    }

    @Test
    fun `refuses a cut off file`() {
        serve(content.copyOf(1_000))
        assertThrows(IOException::class.java) { download(release()) }
    }

    @Test
    fun `stops at a file larger than published`() {
        serve(content)
        assertThrows(IOException::class.java) { download(release(size = 1_000)) }
        assertEquals(0L, target.length())
    }

    @Test
    fun `refuses an error answer`() {
        serve(content, status = "404 Not Found")
        assertThrows(IOException::class.java) { download(release()) }
    }
}
