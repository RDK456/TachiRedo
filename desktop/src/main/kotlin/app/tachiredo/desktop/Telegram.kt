package app.tachiredo.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The phone's sync file, kept as the document pinned in the user's own Telegram bot chat (same as the phone app).
 * Needs the bot's token; the chat is found from the user's first message to the bot.
 */
object Telegram {
    private val tokenFile get() = File(Store.dataDir(), "telegram-token.txt")
    private val chatFile get() = File(Store.dataDir(), "telegram-chat.txt")
    private val client = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).build()

    var token: String
        get() = runCatching { tokenFile.readText().trim().trim('"').removePrefix("bot") }.getOrDefault("")
        set(value) {
            tokenFile.parentFile.mkdirs()
            tokenFile.writeText(value.trim())
            chatFile.delete()
        }

    val signedIn get() = token.isNotEmpty()

    /** The id of the message holding the file last read, so that sending a new one can remove it. */
    private var lastMessage: Long? = null

    private fun call(method: String, body: RequestBody): JsonObject {
        val request = Request.Builder().url("https://api.telegram.org/bot$token/$method").post(body).build()
        client.newCall(request).execute().use { response ->
            val reply = Json.parseToJsonElement(response.body.string()).jsonObject
            check(reply["ok"]?.jsonPrimitive?.contentOrNull == "true") {
                (reply["description"]?.jsonPrimitive?.contentOrNull ?: "Telegram refused ($method)") +
                    if (method == "getFile") " (bots can download 20 MB at most: update the phone app, sync there once so the file is sent compressed, then sync here)" else ""
            }
            return reply
        }
    }

    private fun form(vararg pairs: Pair<String, String>): RequestBody =
        FormBody.Builder().apply { pairs.forEach { add(it.first, it.second) } }.build()

    private fun chatId(): String {
        runCatching { chatFile.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        val id = call("getUpdates", form()).getValue("result").jsonArray.asReversed().firstNotNullOfOrNull {
            val update = it.jsonObject
            (update["message"] ?: update["channel_post"])?.jsonObject?.get("chat")?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        } ?: error("Send /start to your bot in Telegram, then try again.")
        chatFile.writeText(id)
        return id
    }

    /** Says what works: the token, the chat with the bot, and whether the phone has pinned a sync file yet. */
    fun diagnose(): String = runCatching {
        check(signedIn) { "Enter the bot token first." }
        val name = call("getMe", form()).getValue("result").jsonObject["username"]?.jsonPrimitive?.contentOrNull
        val chat = chatId()
        val pinned = call("getChat", form("chat_id" to chat)).getValue("result").jsonObject["pinned_message"]?.jsonObject
        val file = pinned?.get("document")?.jsonObject
        "Bot @$name works. Chat found. " + if (file != null) "The phone's sync file is pinned (${file["file_size"]?.jsonPrimitive?.contentOrNull ?: "?"} bytes)." else "No sync file is pinned yet: sync once on the phone (Telegram service) first."
    }.getOrElse { "Not working: ${it.message}" }

    /** The pinned sync file, or null when none is pinned yet. */
    fun pull(): ByteArray? {
        check(signedIn) { "Enter the Telegram bot token first." }
        val message = call("getChat", form("chat_id" to chatId())).getValue("result").jsonObject["pinned_message"]?.jsonObject
        lastMessage = message?.get("message_id")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
        val fileId = message?.get("document")?.jsonObject?.get("file_id")?.jsonPrimitive?.contentOrNull ?: return null
        val path = call("getFile", form("file_id" to fileId)).getValue("result").jsonObject.getValue("file_path").jsonPrimitive.content
        client.newCall(Request.Builder().url("https://api.telegram.org/file/bot$token/$path").build()).execute().use {
            check(it.isSuccessful) { "Could not download the sync file (${it.code})" }
            return SyncCrypto.open(it.body.bytes(), Options["sync_passphrase", ""])
        }
    }

    /** Sends [bytes] as the new pinned sync file and removes the one that was read. */
    fun push(plain: ByteArray) {
        val bytes = SyncCrypto.seal(plain, Options["sync_passphrase", ""])
        val chat = chatId()
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chat)
            .addFormDataPart("document", "tachiredo-sync.proto", bytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val sent = call("sendDocument", body).getValue("result").jsonObject.getValue("message_id").jsonPrimitive.content
        call("pinChatMessage", form("chat_id" to chat, "message_id" to sent, "disable_notification" to "true"))
        // Failing to tidy up is not a failed sync
        lastMessage?.let { runCatching { call("deleteMessage", form("chat_id" to chat, "message_id" to it.toString())) } }
        lastMessage = sent.toLongOrNull()
    }
}
