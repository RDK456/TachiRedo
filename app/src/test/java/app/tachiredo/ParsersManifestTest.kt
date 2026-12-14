package app.tachiredo

import app.tachiredo.parsers.ParsersManifest
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import okio.ByteString.Companion.toByteString
import org.junit.jupiter.api.Test
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.Signature

class ParsersManifestTest {

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val hash = "a".repeat(64)

    private fun envelope(file: String = "parsers-v1-2.zip", tamper: Boolean = false): ByteArray {
        val payload = """{"format":1,"api":1,"version":2,"revision":"abc","minSdk":26,"file":"$file",
            "size":10,"sha256":"$hash","dex":[{"name":"classes.dex","size":10,"sha256":"$hash"}]}"""
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keys.private)
            update(payload.toByteArray())
            sign()
        }
        val sent = if (tamper) payload.replace("\"version\":2", "\"version\":9") else payload
        return """{"payload":"${sent.toByteArray().base64()}","signature":"${signature.base64()}"}""".toByteArray()
    }

    private fun ByteArray.base64() = toByteString().base64()

    @Test
    fun `a signed manifest is read`() {
        ParsersManifest.read(envelope(), keys.public).version shouldBe 2
    }

    @Test
    fun `changed, foreign-keyed and path-like manifests are refused`() {
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        shouldThrow<IOException> { ParsersManifest.read(envelope(tamper = true), keys.public) }
        shouldThrow<IOException> { ParsersManifest.read(envelope(), other.public) }
        shouldThrow<IOException> { ParsersManifest.read(envelope(file = "../x.zip"), keys.public) }
        shouldThrow<IOException> { ParsersManifest.read("{}".toByteArray(), keys.public) }
    }
}
