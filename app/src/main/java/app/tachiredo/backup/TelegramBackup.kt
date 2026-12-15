package app.tachiredo.backup

import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody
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
        call(token, "sendDocument", body)
    }

    /** Confirms the bot can write to the chat. */
    suspend fun greet(token: String, chat: String) {
        val body = FormBody.Builder()
            .add("chat_id", chat)
            .add("text", "TachiRedo backups will be sent here.")
            .build()
        call(token, "sendMessage", body)
    }

    /** The chat the bot most recently heard from: add it to a group or channel, then call this. */
    suspend fun detectChat(token: String): String? {
        val reply = call(token, "getUpdates", null)
        return Json.parseToJsonElement(reply).jsonObject["result"]?.jsonArray.orEmpty()
            .reversed()
            .firstNotNullOfOrNull { update ->
                update.jsonObject.values.filterIsInstance<JsonObject>()
                    .firstNotNullOfOrNull { (it["chat"] as? JsonObject)?.get("id")?.jsonPrimitive?.content }
            }
    }

    /**
     * The chat id in what the user pasted: an id, @name, a public t.me link or the link of a message in a private
     * group or channel. Null for invite links, which Telegram does not let bots follow.
     */
    fun parseChat(input: String): String? {
        val text = input.trim()
        if (text.matches(Regex("-?[0-9]+|@[A-Za-z0-9_]{4,}"))) return text
        val path = Regex("^(?:https?://)?(?:t|telegram)\\.me/(.+)$").find(text)?.groupValues?.get(1) ?: return null
        Regex("^c/([0-9]+)(?:/.*)?$").find(path)?.let { return "-100${it.groupValues[1]}" }
        val name = path.substringBefore('/').substringBefore('?')
        return if (name != "joinchat" && name.matches(Regex("[A-Za-z0-9_]{4,}"))) "@$name" else null
    }

    private suspend fun call(token: String, method: String, body: RequestBody?): String {
        // Bot tokens look like 123456:AbC-_x; anything else would change the request path
        require(token.matches(Regex("[0-9]+:[A-Za-z0-9_-]+"))) { "Invalid Telegram bot token" }
        val request = Request.Builder()
            .url("https://api.telegram.org/bot$token/$method")
            .apply { if (body != null) post(body) }
            .build()
        return Injekt.get<NetworkHelper>().strictClient.newCall(request).awaitSuccess().use { it.body.string() }
    }
}
