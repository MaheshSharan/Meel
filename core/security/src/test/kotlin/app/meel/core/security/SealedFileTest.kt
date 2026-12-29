package app.meel.core.security

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private const val HEAD = 5 + 16
private const val SEALED_CHUNK = 64 * 1_024 + 16

/** The layout without the slow password hashing, which needs Android's native code. */
class SealedFileTest {
    private val salt = ByteArray(16) { it.toByte() }
    private val key = { from: ByteArray -> MessageDigest.getInstance("SHA-256").digest(from) }
    private val content = ByteArray(200_000) { (it * 31 + it / 7_000).toByte() }

    private fun seal(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        // In uneven pieces, as a compressor writes them.
        SealedFile.write(out, salt, key(salt)).use { sealed -> bytes.asList().chunked(7_001).forEach { sealed.write(it.toByteArray()) } }
        return out.toByteArray()
    }

    private fun open(file: ByteArray) = SealedFile.read(file.inputStream(), key).readBytes()

    private fun refused(file: ByteArray) {
        assertThrows(WrongPasswordException::class.java) { open(file) }
    }

    @Test
    fun `gives back what was sealed, also around the chunk size`() {
        listOf(0, 1, 64 * 1_024 - 1, 64 * 1_024, 64 * 1_024 + 1, 128 * 1_024, content.size).forEach {
            assertArrayEquals(content.copyOf(it), open(seal(content.copyOf(it))))
        }
    }

    @Test
    fun `a changed byte anywhere is caught`() {
        val file = seal(content)
        listOf(6, HEAD, HEAD + SEALED_CHUNK + 100, file.size - 1).forEach { at ->
            refused(file.clone().also { it[at] = (it[at] + 1).toByte() })
        }
    }

    @Test
    fun `a cut file is caught, also at the end of a chunk`() {
        val file = seal(content)
        listOf(file.size - 1, HEAD + 2 * SEALED_CHUNK, HEAD + SEALED_CHUNK, HEAD + 10, HEAD).forEach { refused(file.copyOf(it)) }
        assertThrows(IllegalArgumentException::class.java) { open(file.copyOf(HEAD - 1)) }
    }

    @Test
    fun `moved, repeated and added chunks are caught`() {
        val file = seal(content)
        val head = file.copyOf(HEAD)
        val chunks = file.drop(HEAD).chunked(SEALED_CHUNK).map { it.toByteArray() }
        fun join(vararg parts: ByteArray) = parts.fold(head) { all, part -> all + part }
        refused(join(chunks[1], chunks[0], chunks[2], chunks[3]))
        refused(join(chunks[0], chunks[0], chunks[1], chunks[2], chunks[3]))
        refused(join(chunks[0], chunks[2], chunks[3]))
        refused(file + chunks[3])
    }

    @Test
    fun `a file from an earlier version still opens`() {
        val nonce = ByteArray(12) { 9 }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key(salt), "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD("MEEL1".encodeToByteArray())
        val file = "MEEL1".encodeToByteArray() + salt + nonce + cipher.doFinal(content)

        assertArrayEquals(content, open(file))
        refused(file.copyOf(file.size - 1))
    }

    @Test
    fun `other files are told apart`() {
        assertThrows(IllegalArgumentException::class.java) { open(ByteArray(100)) }
        assertThrows(NewerFormatException::class.java) { open("MEEL3".encodeToByteArray() + ByteArray(100)) }
    }
}
