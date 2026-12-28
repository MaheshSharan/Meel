package app.meel.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** [open] unwraps the stored key, and is only asked for when there is one. */
internal fun isKeyLost(hasDatabase: Boolean, hasKeyFile: Boolean, open: () -> Unit): Boolean {
    if (!hasKeyFile) return hasDatabase
    return try {
        open()
        false
    } catch (_: AEADBadTagException) { // wrapped by another key
        true
    } catch (_: InvalidKeyException) {
        true
    } catch (_: UnrecoverableKeyException) {
        true
    } catch (_: IllegalArgumentException) { // a damaged key file
        true
    }
}

/**
 * The random 256-bit database key, stored on disk wrapped by a hardware-backed key.
 * It needs no unlock, because steps and runs are recorded while the screen is locked.
 */
@Singleton
class DatabaseKey @Inject constructor(@ApplicationContext context: Context) {
    private val wrapped = AtomicFile(File(context.noBackupFilesDir, "database.key"))

    /** Pass [databaseExists] so a lost key fails loudly instead of being replaced over existing data. */
    @Synchronized
    fun loadOrCreate(databaseExists: Boolean): ByteArray {
        if (wrapped.baseFile.exists()) return unwrap(wrapped.readFully())
        check(!databaseExists) { "Database exists but its key is missing" }
        val key = ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes)
        val out = wrapped.startWrite()
        try {
            out.write(wrap(key))
            wrapped.finishWrite(out)
        } catch (e: Exception) {
            wrapped.failWrite(out)
            throw e
        }
        return key
    }

    /**
     * True when the key to the database is gone for good, as after the phone's key store was cleared. A failure that
     * may pass is thrown instead, so nobody is asked to delete data that could still be opened.
     */
    @Synchronized
    fun isLost(databaseExists: Boolean): Boolean = isKeyLost(databaseExists, wrapped.baseFile.exists()) {
        // Without this the unwrapping would make a new wrapping key, which could never open what the old one locked.
        if (!keyStore().containsAlias(ALIAS)) throw UnrecoverableKeyException()
        unwrap(wrapped.readFully())
    }

    /** Drops a lost key, so the next use makes a new one. The database it locked must be deleted too. */
    @Synchronized
    fun forget() {
        wrapped.delete()
        keyStore().deleteEntry(ALIAS)
    }

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun wrap(key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrappingKey()) }
        return cipher.iv + cipher.doFinal(key)
    }

    private fun unwrap(blob: ByteArray): ByteArray {
        val spec = GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, wrappingKey(), spec) }
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }

    private fun wrappingKey(): SecretKey {
        val store = keyStore()
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(ALIAS, purposes)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(spec)
            generateKey()
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "meel.database"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BYTES = 32
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
