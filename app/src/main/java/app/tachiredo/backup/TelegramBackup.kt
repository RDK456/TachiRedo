package app.tachiredo.backup

import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.domain.backup.service.BackupPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Sends an automatic backup to the user's own Telegram bot, when one is set up. */
object TelegramBackup {

    suspend fun upload(file: UniFile) {
        val preferences = Injekt.get<BackupPreferences>()
        val token = preferences.telegramBotToken.get().trim()
        val chat = preferences.telegramChatId.get().trim()
        if (token.isEmpty() || chat.isEmpty()) return
        // Bot tokens look like 123456:AbC-_x; anything else would change the request path
        require(token.matches(Regex("[0-9]+:[A-Za-z0-9_-]+"))) { "Invalid Telegram bot token" }

        val bytes = file.openInputStream().use { it.readBytes() }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chat)
            .addFormDataPart(
                "document",
                file.name ?: "tachiredo.tachibk",
                bytes.toRequestBody("application/octet-stream".toMediaType()),
            )
            .build()
        val request = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendDocument")
            .post(body)
            .build()
        Injekt.get<NetworkHelper>().client.newCall(request).awaitSuccess().close()
    }
}
