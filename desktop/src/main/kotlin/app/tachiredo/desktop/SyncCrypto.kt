package app.tachiredo.desktop

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encryption for the sync file: AES-256-GCM with a key made from the user's passphrase. The same code is in
 * the phone app and the PC app, and the two must stay identical.
 */
internal object SyncCrypto {
    private val MAGIC = "TRENC1".toByteArray()

    fun isSealed(bytes: ByteArray) = bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    private fun cipher(mode: Int, passphrase: String, salt: ByteArray, iv: ByteArray): Cipher {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 120_000, 256)
        val key = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, iv)) }
    }

    /** [bytes] locked with [passphrase], or as they are when no passphrase is set. */
    fun seal(bytes: ByteArray, passphrase: String): ByteArray {
        if (passphrase.isEmpty()) return bytes
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        return MAGIC + salt + iv + cipher(Cipher.ENCRYPT_MODE, passphrase, salt, iv).doFinal(bytes)
    }

    /** Throws rather than return something wrong, so that a sync stops before it writes over a file it cannot read. */
    fun open(bytes: ByteArray, passphrase: String): ByteArray {
        if (!isSealed(bytes)) return bytes
        check(passphrase.isNotEmpty()) { "The sync file is encrypted. Enter the same sync passphrase on this device." }
        try {
            val salt = bytes.copyOfRange(6, 22)
            val iv = bytes.copyOfRange(22, 34)
            return cipher(Cipher.DECRYPT_MODE, passphrase, salt, iv).doFinal(bytes, 34, bytes.size - 34)
        } catch (e: Exception) {
            throw IllegalStateException("The sync file could not be unlocked. Check the sync passphrase.", e)
        }
    }
}
