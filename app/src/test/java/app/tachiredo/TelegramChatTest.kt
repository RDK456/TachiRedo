package app.tachiredo

import app.tachiredo.backup.TelegramBackup
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TelegramChatTest {

    @Test
    fun `reads the chat out of what was pasted, but not invite links`() {
        TelegramBackup.parseChat(" -1001234567 ") shouldBe "-1001234567"
        TelegramBackup.parseChat("@my_backups") shouldBe "@my_backups"
        TelegramBackup.parseChat("https://t.me/my_backups/12") shouldBe "@my_backups"
        TelegramBackup.parseChat("t.me/c/1234567890/5") shouldBe "-1001234567890"
        TelegramBackup.parseChat("https://t.me/+AbCdEfGh") shouldBe null
        TelegramBackup.parseChat("https://t.me/joinchat/AbCdEfGh") shouldBe null
        TelegramBackup.parseChat("https://example.com/my_backups") shouldBe null
    }
}
