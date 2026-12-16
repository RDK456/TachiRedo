package eu.kanade.tachiyomi.data.sync.service

import android.content.Context
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.sync.SyncNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

/**
 * Syncs through the user's own Telegram bot: the sync file is the document pinned in the bot's chat with the user.
 * Each sync reads that pinned file, merges it, and pins the merged file as a new message (the old one is deleted).
 * Needs only the bot's token; the chat is found from the user's first message to the bot.
 */
class TelegramSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
    private val notifier: SyncNotifier,
    private val protoBuf: ProtoBuf = Injekt.get(),
) : SyncService(context, json, syncPreferences) {

    private val token = syncPreferences.telegramToken.get().trim().trim('"').removePrefix("bot")
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun doSync(syncData: SyncData): Backup? = withContext(Dispatchers.IO) {
        try {
            require(token.isNotEmpty()) { "Enter the Telegram bot token first." }
            val chat = chatId()
            val (remote, oldMessage) = pinned(chat)
            // A file that cannot be read as sync data stops the sync here, so that nothing is written over it
            val merged = if (remote == null || remote.isEmpty()) {
                syncData
            } else {
                mergeSyncData(syncData, SyncData(backup = protoBuf.decodeFromByteArray(Backup.serializer(), unzip(remote))))
            }
            val mine = syncData.backup?.backupManga.orEmpty().mapTo(HashSet()) { it.source to it.url }
            val newHere = merged.backup?.backupManga.orEmpty().count { (it.source to it.url) !in mine }
            // Nothing is sent when the file already holds everything: the pinned file is the latest, and stays so
            // A passphrase set since the last upload means the file has to be sent again, locked
            val needsSealing = remote != null && syncPreferences.syncPassphrase.get().isNotEmpty() &&
                !app.tachiredo.sync.SyncCrypto.isSealed(remote)
            val changed = remote == null || remote.isEmpty() || needsSealing ||
                !merged.backup!!.let { protoBuf.encodeToByteArray(Backup.serializer(), it) }
                    .contentEquals(protoBuf.encodeToByteArray(Backup.serializer(), protoBuf.decodeFromByteArray(Backup.serializer(), unzip(remote))))
            if (changed) merged.backup?.let { push(chat, app.tachiredo.sync.SyncCrypto.seal(zip(protoBuf.encodeToByteArray(Backup.serializer(), it)), syncPreferences.syncPassphrase.get()), oldMessage) }
            syncPreferences.lastSyncNote.set(
                "Pulled the latest: $newHere new titles here. " + if (changed) "Sent your changes, so the file is the latest." else "The file already had everything.",
            )
            merged.backup
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e) { "Telegram sync failed" }
            notifier.showSyncError("Could not sync through Telegram: ${e.message}")
            null
        }
    }

    /** Telegram lets a bot download 20 MB at most, so the file is sent compressed (a big library is far over that plain). */
    private fun zip(bytes: ByteArray) = java.io.ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun unzip(sealed: ByteArray): ByteArray {
        val bytes = app.tachiredo.sync.SyncCrypto.open(sealed, syncPreferences.syncPassphrase.get())
        return if (bytes.size > 1 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            java.util.zip.GZIPInputStream(bytes.inputStream()).readBytes()
        } else {
            bytes
        }
    }

    private fun call(method: String, body: okhttp3.RequestBody): JsonObject {
        val request = Request.Builder().url("https://api.telegram.org/bot$token/$method").post(body).build()
        client.newCall(request).execute().use { response ->
            val reply = Json.parseToJsonElement(response.body.string()).jsonObject
            if (reply["ok"]?.jsonPrimitive?.contentOrNull != "true") {
                throw IllegalStateException(
                    (reply["description"]?.jsonPrimitive?.contentOrNull ?: "Telegram refused ($method)") +
                        if (method == "getFile") {
                            " (bots can download 20 MB at most; sync again on the phone with this version, which sends it compressed)"
                        } else {
                            "" +
                                if (reply["error_code"]?.jsonPrimitive?.contentOrNull == "401") " (the bot token is wrong: copy it again from @BotFather)" else ""
                        },
                )
            }
            return reply
        }
    }

    private fun form(vararg pairs: Pair<String, String>) =
        FormBody.Builder().apply { pairs.forEach { add(it.first, it.second) } }.build()

    /** The saved chat, or the one the user wrote from: they must have sent the bot a message (like /start). */
    private fun chatId(): String {
        syncPreferences.telegramChat.get().takeIf { it.isNotEmpty() }?.let { return it }
        val updates = call("getUpdates", form()).getValue("result").jsonArray
        val id = updates.asReversed().firstNotNullOfOrNull {
            val update = it.jsonObject
            (update["message"] ?: update["channel_post"])?.jsonObject?.get("chat")?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        } ?: throw IllegalStateException("Send /start to your bot in Telegram, then sync again.")
        syncPreferences.telegramChat.set(id)
        return id
    }

    /** The pinned sync file's bytes and message id, or nulls when nothing is pinned yet. */
    private fun pinned(chat: String): Pair<ByteArray?, Long?> {
        val message = call("getChat", form("chat_id" to chat)).getValue("result").jsonObject["pinned_message"]?.jsonObject
        val fileId = message?.get("document")?.jsonObject?.get("file_id")?.jsonPrimitive?.contentOrNull
            ?: return null to null
        val path = call("getFile", form("file_id" to fileId)).getValue("result").jsonObject
            .getValue("file_path").jsonPrimitive.content
        val bytes = client.newCall(Request.Builder().url("https://api.telegram.org/file/bot$token/$path").build())
            .execute().use {
                check(it.isSuccessful) { "Could not download the sync file (${it.code})" }
                it.body.bytes()
            }
        return bytes to message["message_id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
    }

    private fun push(chat: String, bytes: ByteArray, oldMessage: Long?) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chat)
            .addFormDataPart("document", "tachiredo-sync.proto.gz", bytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val sent = call("sendDocument", body).getValue("result").jsonObject.getValue("message_id").jsonPrimitive.content
        call("pinChatMessage", form("chat_id" to chat, "message_id" to sent, "disable_notification" to "true"))
        // Only the newest file is kept; failing to tidy up is not a failed sync
        oldMessage?.let { runCatching { call("deleteMessage", form("chat_id" to chat, "message_id" to it.toString())) } }
    }
}
