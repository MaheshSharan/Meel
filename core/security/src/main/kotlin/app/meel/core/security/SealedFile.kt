package app.meel.core.security

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val CHUNK_BYTES = 64 * 1_024
private const val TAG_BYTES = 16
private const val NONCE_BYTES = 12
internal const val SALT_BYTES = 16

/**
 * The layout of an encrypted file. It starts with a mark and the salt of its key.
 *
 * MEEL2 then holds AES-GCM chunks of 64 KB, so a file of any size passes through little memory.
 * A chunk's nonce is its number and whether it is the last one, which catches chunks that were moved,
 * dropped or added. The salt, and with it the key, is new for every file, so no nonce is used twice.
 *
 * MEEL1, written by earlier versions, holds a nonce and one AES-GCM block over everything.
 * It can only be checked as a whole, so it is read into memory.
 */
internal object SealedFile {
    private val ONE_BLOCK = "MEEL1".encodeToByteArray()
    private val CHUNKS = "MEEL2".encodeToByteArray()
    private val FAMILY = "MEEL".encodeToByteArray()

    /** How many bytes [kind] needs. */
    const val MARK_BYTES = 5

    enum class Kind { ONE_BLOCK, CHUNKS, NEWER }

    /** Null when [head], the start of a file, is not one of these. */
    fun kind(head: ByteArray): Kind? = when {
        head.size < MARK_BYTES || !head.copyOf(FAMILY.size).contentEquals(FAMILY) -> null
        head.copyOf(MARK_BYTES).contentEquals(ONE_BLOCK) -> Kind.ONE_BLOCK
        head.copyOf(MARK_BYTES).contentEquals(CHUNKS) -> Kind.CHUNKS
        else -> Kind.NEWER
    }

    /** What is written to the result is sealed into [output]. Closing it writes the last chunk. */
    fun write(output: OutputStream, salt: ByteArray, key: ByteArray): OutputStream {
        output.write(CHUNKS)
        output.write(salt)
        return ChunkWriter(output, SecretKeySpec(key, "AES"))
    }

    /**
     * The content of a sealed file. [key] turns the salt of the file into its key. Reading throws
     * [WrongPasswordException] at the first part that does not check out, so only a stream read to its end is whole.
     */
    fun read(input: InputStream, key: (salt: ByteArray) -> ByteArray): InputStream {
        val data = DataInputStream(input)
        val mark = ByteArray(MARK_BYTES)
        val salt = ByteArray(SALT_BYTES)
        val kind = try {
            data.readFully(mark)
            kind(mark).also { data.readFully(salt) }
        } catch (e: EOFException) {
            throw IllegalArgumentException("Not a Meel backup", e)
        }
        return when (kind) {
            Kind.CHUNKS -> ChunkReader(data, SecretKeySpec(key(salt), "AES"))
            Kind.ONE_BLOCK -> {
                val nonce = ByteArray(NONCE_BYTES).also(data::readFully)
                val cipher = cipher(Cipher.DECRYPT_MODE, SecretKeySpec(key(salt), "AES"), nonce).apply { updateAAD(ONE_BLOCK) }
                checked { cipher.doFinal(data.readBytes()) }.inputStream()
            }
            Kind.NEWER -> throw NewerFormatException()
            null -> throw IllegalArgumentException("Not a Meel backup")
        }
    }

    private fun cipher(mode: Int, key: SecretKeySpec, nonce: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce)) }

    private fun chunkCipher(mode: Int, key: SecretKeySpec, number: Long, isLast: Boolean): Cipher {
        val nonce = ByteBuffer.allocate(NONCE_BYTES).putLong(number).put(NONCE_BYTES - 1, if (isLast) 1 else 0)
        return cipher(mode, key, nonce.array())
    }

    private inline fun checked(open: () -> ByteArray): ByteArray = try {
        open()
    } catch (e: GeneralSecurityException) {
        throw WrongPasswordException().initCause(e)
    }

    /** Holds one chunk back until it is known whether more follows. */
    private class ChunkWriter(private val output: OutputStream, private val key: SecretKeySpec) : OutputStream() {
        private val chunk = ByteArray(CHUNK_BYTES)
        private var filled = 0
        private var number = 0L
        private var isClosed = false

        override fun write(byte: Int) = write(byteArrayOf(byte.toByte()))

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            check(!isClosed) { "Closed" }
            var from = offset
            while (from < offset + length) {
                if (filled == CHUNK_BYTES) seal(isLast = false)
                val count = minOf(CHUNK_BYTES - filled, offset + length - from)
                bytes.copyInto(chunk, filled, from, from + count)
                filled += count
                from += count
            }
        }

        private fun seal(isLast: Boolean) {
            output.write(chunkCipher(Cipher.ENCRYPT_MODE, key, number++, isLast).doFinal(chunk, 0, filled))
            filled = 0
        }

        override fun close() {
            if (isClosed) return
            isClosed = true
            output.use { seal(isLast = true) }
        }
    }

    private class ChunkReader(input: InputStream, private val key: SecretKeySpec) : InputStream() {
        private val input = PushbackInputStream(input)
        private val sealed = ByteArray(CHUNK_BYTES + TAG_BYTES)
        private var chunk = ByteArray(0)
        private var position = 0
        private var number = 0L
        private var isAtEnd = false

        override fun read(): Int = if (fill()) chunk[position++].toInt() and 0xFF else -1

        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (!fill()) return -1
            val count = minOf(length, chunk.size - position)
            chunk.copyInto(bytes, offset, position, position + count)
            position += count
            return count
        }

        override fun close() = input.close()

        /** False once everything has been read. */
        private fun fill(): Boolean {
            while (position == chunk.size) {
                if (isAtEnd) return false
                var count = 0
                while (count < sealed.size) {
                    val more = input.read(sealed, count, sealed.size - count)
                    if (more < 0) break
                    count += more
                }
                val next = input.read()
                if (next >= 0) input.unread(next)
                isAtEnd = next < 0
                chunk = checked { chunkCipher(Cipher.DECRYPT_MODE, key, number++, isAtEnd).doFinal(sealed, 0, count) }
                position = 0
            }
            return true
        }
    }
}
