package app.meel.core.security

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

class WrongPasswordException : Exception()

/** A sealed file in a layout this version does not know yet. */
class NewerFormatException : Exception()

/** Password hashing, recovery codes and the keys of sealed backups. All slow work leaves the main thread. */
@Singleton
class Passwords @Inject constructor() {
    private val argon2 by lazy { Argon2Kt() }
    private val random = SecureRandom()

    suspend fun hash(password: String): String = withContext(Dispatchers.Default) {
        derive(password, bytes(SALT_BYTES)).encodedOutputAsString()
    }

    suspend fun matches(password: String, hash: String): Boolean = withContext(Dispatchers.Default) {
        argon2.verify(Argon2Mode.ARGON2_ID, hash, password.encodeToByteArray())
    }

    /** Ten one-time codes of about 50 random bits each, without letters that look alike. */
    fun newRecoveryCodes(): List<String> = List(10) {
        List(10) { ALPHABET[random.nextInt(ALPHABET.length)] }.chunked(5).joinToString("-") { it.joinToString("") }
    }

    fun hashCode(code: String): String {
        val plain = code.uppercase().filter { it in ALPHABET }
        return MessageDigest.getInstance("SHA-256").digest(plain.encodeToByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** What is written to the result is sealed with [password] into [output], see [SealedFile]. Close it when done. */
    suspend fun seal(output: OutputStream, password: String): OutputStream = withContext(Dispatchers.Default) {
        val salt = bytes(SALT_BYTES)
        SealedFile.write(output, salt, key(password, salt))
    }

    /**
     * Reads sealed files with [password], keeping the key so a second reading costs nothing. Reading throws
     * [WrongPasswordException] for a wrong password or a damaged file; they cannot be told apart.
     */
    fun unsealer(password: String): (InputStream) -> InputStream {
        var last: Pair<ByteArray, ByteArray>? = null
        return { input ->
            SealedFile.read(input) { salt ->
                last?.takeIf { it.first.contentEquals(salt) }?.second ?: key(password, salt).also { last = salt to it }
            }
        }
    }

    /** True when [head], the start of a file, marks a sealed one. */
    fun isSealed(head: ByteArray) = SealedFile.kind(head) != null

    /** True for a file that has to fit in memory to be read. */
    fun isOneBlock(head: ByteArray) = SealedFile.kind(head) == SealedFile.Kind.ONE_BLOCK

    private fun key(password: String, salt: ByteArray) = derive(password, salt).rawHashAsByteArray()

    /** Argon2id, 3 passes over 64 MB. */
    private fun derive(password: String, salt: ByteArray) =
        argon2.hash(Argon2Mode.ARGON2_ID, password.encodeToByteArray(), salt, 3, 65_536, 1, 32)

    private fun bytes(count: Int) = ByteArray(count).also(random::nextBytes)

    private companion object {
        const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    }
}
