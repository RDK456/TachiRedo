package app.tachiredo.sync

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncCryptoTest {
    private val data = "library".toByteArray()

    @Test
    fun `round trip`() {
        val sealed = SyncCrypto.seal(data, "correct horse")
        assertTrue(SyncCrypto.isSealed(sealed))
        assertArrayEquals(data, SyncCrypto.open(sealed, "correct horse"))
    }

    @Test
    fun `wrong or missing passphrase and tampering all throw`() {
        val sealed = SyncCrypto.seal(data, "correct horse")
        assertThrows(IllegalStateException::class.java) { SyncCrypto.open(sealed, "wrong") }
        assertThrows(IllegalStateException::class.java) { SyncCrypto.open(sealed, "") }
        assertThrows(IllegalStateException::class.java) { SyncCrypto.open(sealed.copyOf(20), "correct horse") }
        sealed[sealed.size - 1] = (sealed.last() + 1).toByte()
        assertThrows(IllegalStateException::class.java) { SyncCrypto.open(sealed, "correct horse") }
    }

    @Test
    fun `plain files stay readable and no passphrase means no change`() {
        assertArrayEquals(data, SyncCrypto.open(data, "anything"))
        assertArrayEquals(data, SyncCrypto.seal(data, ""))
    }
}
