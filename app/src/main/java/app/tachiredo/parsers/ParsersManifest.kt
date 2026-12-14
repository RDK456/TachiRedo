package app.tachiredo.parsers

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.decodeBase64
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * What is published along with a file of newer parsers, after Kotatsu-Redo's (GPL-3.0).
 *
 * A file of parsers is code that runs with everything the app can reach, so it only exists read out of a signed
 * envelope: nothing is taken on the word of the place it was downloaded from.
 */
@Serializable
data class ParsersManifest(
    val format: Int,
    val api: Int,
    val version: Long,
    val revision: String,
    val minSdk: Int,
    val file: String,
    val size: Long,
    val sha256: String,
    val dex: List<DexFile>,
) {

    @Serializable
    data class DexFile(val name: String, val size: Long, val sha256: String)

    @Serializable
    private data class Envelope(val payload: String, val signature: String)

    companion object {

        const val MAX_ENVELOPE_SIZE = 64 * 1024
        private const val MAX_FILE_SIZE = 64L * 1024 * 1024
        private const val MAX_DEX_FILES = 16
        private val FILE_NAME = Regex("[A-Za-z0-9._-]{1,120}\\.zip")
        private val DEX_NAME = Regex("classes[0-9]{0,2}\\.dex")
        private val SHA256 = Regex("[0-9a-f]{64}")
        private val REVISION = Regex("[A-Za-z0-9._-]{1,64}")
        private val json = Json { ignoreUnknownKeys = true }

        fun readKey(base64: String): PublicKey =
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(base64.decode()))

        /**
         * @throws IOException if [envelope] is not signed with [key], or says anything unexpected
         */
        fun read(envelope: ByteArray, key: PublicKey): ParsersManifest {
            if (envelope.size > MAX_ENVELOPE_SIZE) throw IOException("Too large to be a manifest")
            val (payload, signature) = try {
                json.decodeFromString(Envelope.serializer(), envelope.decodeToString())
                    .let { it.payload.decode() to it.signature.decode() }
            } catch (e: IllegalArgumentException) {
                throw IOException("Not a manifest", e)
            }
            val signed = try {
                Signature.getInstance("SHA256withECDSA").run {
                    initVerify(key)
                    update(payload)
                    verify(signature)
                }
            } catch (e: GeneralSecurityException) {
                false
            }
            if (!signed) throw IOException("The manifest is not signed with a key this app trusts")
            val manifest = try {
                json.decodeFromString(serializer(), payload.decodeToString())
            } catch (e: IllegalArgumentException) {
                throw IOException("The manifest is signed, and cannot be read", e)
            }
            if (!manifest.isSane()) throw IOException("The manifest says something unexpected")
            return manifest
        }

        private fun String.decode(): ByteArray = decodeBase64()?.toByteArray() ?: throw IOException("Not Base64")

        private fun ParsersManifest.isSane(): Boolean =
            format == 1 &&
                version > 0 &&
                REVISION.matches(revision) &&
                FILE_NAME.matches(file) &&
                size in 1..MAX_FILE_SIZE &&
                SHA256.matches(sha256) &&
                dex.size in 1..MAX_DEX_FILES &&
                dex.distinctBy { it.name }.size == dex.size &&
                dex.all { DEX_NAME.matches(it.name) && it.size in 1..MAX_FILE_SIZE && SHA256.matches(it.sha256) }
    }
}
