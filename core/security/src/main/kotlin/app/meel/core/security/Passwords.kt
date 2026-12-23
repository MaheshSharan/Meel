package app.meel.core.security

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

class WrongPasswordException : Exception()

/** Password hashing, recovery codes and the sealed backup format. All slow work leaves the main thread. */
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

    suspend fun seal(content: ByteArray, password: String): ByteArray = withContext(Dispatchers.Default) {
        val salt = bytes(SALT_BYTES)
        val iv = bytes(IV_BYTES)
        val sealed = cipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(content)
        MAGIC + salt + iv + sealed
    }

    /** Throws [WrongPasswordException] for a wrong password or a damaged file; they cannot be told apart. */
    suspend fun open(file: ByteArray, password: String): ByteArray = withContext(Dispatchers.Default) {
        val head = MAGIC.size + SALT_BYTES + IV_BYTES
        require(file.size > head && file.copyOf(MAGIC.size).contentEquals(MAGIC)) { "Not a Meel backup" }
        val salt = file.copyOfRange(MAGIC.size, MAGIC.size + SALT_BYTES)
        val iv = file.copyOfRange(MAGIC.size + SALT_BYTES, head)
        try {
            cipher(Cipher.DECRYPT_MODE, password, salt, iv).doFinal(file, head, file.size - head)
        } catch (e: GeneralSecurityException) {
            throw WrongPasswordException().initCause(e)
        }
    }

    private fun cipher(mode: Int, password: String, salt: ByteArray, iv: ByteArray): Cipher {
        val key = SecretKeySpec(derive(password, salt).rawHashAsByteArray(), "AES")
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(128, iv))
            updateAAD(MAGIC)
        }
    }

    /** Argon2id, 3 passes over 64 MB. */
    private fun derive(password: String, salt: ByteArray) =
        argon2.hash(Argon2Mode.ARGON2_ID, password.encodeToByteArray(), salt, 3, 65_536, 1, 32)

    private fun bytes(count: Int) = ByteArray(count).also(random::nextBytes)

    private companion object {
        const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        const val SALT_BYTES = 16
        const val IV_BYTES = 12
        val MAGIC = "MEEL1".encodeToByteArray()
    }
}
