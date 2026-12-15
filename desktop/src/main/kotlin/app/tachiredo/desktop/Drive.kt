package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.awt.Desktop
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Sync through Google Drive the way the phone does: the user's own Google "Desktop app" key, a sign-in through a page on this PC,
 * and one file, TachiRedo_sync.proto.gz, in the hidden app-data folder. Use the same key file on every device, because the folder
 * belongs to the key.
 */
object Drive {
    private const val FILE = "TachiRedo_sync.proto.gz"
    private const val SCOPES = "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/drive.appdata"
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    private val dir get() = System.getProperty("tachiredo.drive")?.let(::File) ?: Store.dataDir()
    internal val keyFile get() = File(dir, "google-key.json")
    private val tokenFile get() = File(dir, "google-token.txt")
    private val choiceFile get() = File(dir, "sync-service.txt")

    /** Where the PC syncs: "telegram" (default) or "drive". */
    private var serviceState by androidx.compose.runtime.mutableStateOf(choiceFile.takeIf { it.exists() }?.readText()?.trim().takeIf { it == "drive" } ?: "telegram")
    var service: String
        get() = serviceState
        set(v) { serviceState = v; dir.mkdirs(); choiceFile.writeText(v) }

    /** A key built into this app (the way the phone build carries one), used when none was loaded by hand. */
    private fun bundled() = Drive::class.java.getResourceAsStream("/google-key.json")?.use { it.readBytes().toString(Charsets.UTF_8) }
    private fun keyText() = if (keyFile.exists()) keyFile.readText() else bundled()

    val hasKey get() = keyFile.exists() || bundled() != null
    val signedIn get() = tokenFile.exists() && tokenFile.readText().isNotBlank()

    private class Key(val id: String, val secret: String)

    private fun key(): Key {
        val text = keyText() ?: error("Load your Google key file first.")
        val o = json.parseToJsonElement(text).jsonObject["installed"]?.jsonObject ?: error("That is not a Desktop app key.")
        return Key(o["client_id"]!!.jsonPrimitive.content, o["client_secret"]!!.jsonPrimitive.content)
    }

    /** Keeps [source] as the key when it is a Desktop app key, as the phone does. */
    fun importKey(source: File): Boolean {
        val ok = runCatching {
            val o = json.parseToJsonElement(source.readText()).jsonObject["installed"]?.jsonObject
            !o?.get("client_id")?.jsonPrimitive?.contentOrNull.isNullOrEmpty() && !o?.get("client_secret")?.jsonPrimitive?.contentOrNull.isNullOrEmpty()
        }.getOrDefault(false)
        if (ok) { dir.mkdirs(); source.copyTo(keyFile, overwrite = true) }
        return ok
    }

    private fun tokenRequest(vararg pairs: Pair<String, String>): JsonObject {
        val body = FormBody.Builder().apply { pairs.forEach { add(it.first, it.second) } }.build()
        http.newCall(Request.Builder().url("https://oauth2.googleapis.com/token").post(body).build()).execute().use {
            val o = json.parseToJsonElement(it.body.string()).jsonObject
            check(it.isSuccessful) { o["error_description"]?.jsonPrimitive?.contentOrNull ?: o["error"]?.jsonPrimitive?.contentOrNull ?: "Google refused (${it.code})" }
            return o
        }
    }

    /** Opens the browser for the sign-in and waits (up to five minutes) for Google to send it back to this PC. */
    suspend fun signIn(): String = withContext(Dispatchers.IO) {
        val k = key()
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 5 * 60 * 1000
        server.use {
            val redirect = "http://127.0.0.1:${server.localPort}"
            val state = UUID.randomUUID().toString()
            val url = "https://accounts.google.com/o/oauth2/v2/auth".toHttpUrl().newBuilder()
                .addQueryParameter("client_id", k.id).addQueryParameter("redirect_uri", redirect).addQueryParameter("response_type", "code")
                .addQueryParameter("scope", SCOPES).addQueryParameter("access_type", "offline").addQueryParameter("prompt", "consent")
                .addQueryParameter("state", state).build().toString()
            Desktop.getDesktop().browse(URI(url))
            var query: Map<String, String>
            do {
                query = server.accept().use { s ->
                    s.soTimeout = 10_000
                    val line = s.getInputStream().bufferedReader().readLine().orEmpty()
                    val page = "Done. Go back to TachiRedo."
                    s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${page.length}\r\nConnection: close\r\n\r\n$page".toByteArray())
                    parse(line.split(' ').getOrElse(1) { "/" })
                }
            } while (query["state"] != state)
            val code = query["code"] ?: error(query["error"] ?: "Sign-in was refused")
            val tokens = tokenRequest("code" to code, "client_id" to k.id, "client_secret" to k.secret, "redirect_uri" to redirect, "grant_type" to "authorization_code")
            val refresh = tokens["refresh_token"]?.jsonPrimitive?.contentOrNull ?: error("Google sent no refresh token; try again.")
            dir.mkdirs(); tokenFile.writeText(refresh)
        }
        "Signed in to Google Drive"
    }

    internal fun parse(target: String): Map<String, String> =
        target.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    fun signOut() { tokenFile.delete() }

    private fun access(): String {
        check(signedIn) { "Sign in to Google Drive first." }
        val k = key()
        return tokenRequest("refresh_token" to tokenFile.readText().trim(), "client_id" to k.id, "client_secret" to k.secret, "grant_type" to "refresh_token")["access_token"]!!.jsonPrimitive.content
    }

    private fun call(token: String, request: Request.Builder): okhttp3.Response = http.newCall(request.header("Authorization", "Bearer $token").build()).execute()

    private fun findId(token: String): String? {
        val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces", "appDataFolder").addQueryParameter("q", "name = '$FILE'").addQueryParameter("fields", "files(id)").build()
        call(token, Request.Builder().url(url)).use {
            check(it.isSuccessful) { "Google Drive answered ${it.code}" }
            return json.parseToJsonElement(it.body.string()).jsonObject["files"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        }
    }

    /** The phone's file, or null when none has been sent yet. */
    fun pull(): ByteArray? {
        val token = access()
        val id = findId(token) ?: return null
        call(token, Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id?alt=media")).use {
            check(it.isSuccessful) { "Could not download the sync file (${it.code})" }
            return it.body.bytes()
        }
    }

    /** Replaces the phone's file with [bytes] (already compressed, as the phone writes it), or creates it. */
    fun push(bytes: ByteArray) {
        val token = access()
        val id = findId(token)
        val media = bytes.toRequestBody("application/octet-stream".toMediaType())
        val request = if (id != null) {
            Request.Builder().url("https://www.googleapis.com/upload/drive/v3/files/$id?uploadType=media").patch(media)
        } else {
            val meta = """{"name":"$FILE","parents":["appDataFolder"],"mimeType":"application/x-gzip"}""".toRequestBody("application/json".toMediaType())
            val body = MultipartBody.Builder().setType("multipart/related".toMediaType()).addPart(meta).addPart(media).build()
            Request.Builder().url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart").post(body)
        }
        call(token, request).use { check(it.isSuccessful) { "Could not upload the sync file (${it.code})" } }
    }

    /** Deletes the sync file from Drive (the phone's "Clear sync data"). */
    fun purge(): String {
        val token = access()
        val id = findId(token) ?: return "Nothing to clear"
        call(token, Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id").delete()).use { check(it.isSuccessful) { "Google Drive answered ${it.code}" } }
        return "Sync data cleared from Google Drive"
    }
}

/** Sync through whichever service is chosen in Settings. */
internal fun syncRemote(store: Store, pull: Boolean = true, push: Boolean = true): String =
    if (Drive.service == "drive") syncWithDrive(store, pull, push) else syncWithTelegram(store, pull, push)

internal fun syncWithDrive(store: Store, pull: Boolean = true, push: Boolean = true): String = runCatching {
    val bytes = Drive.pull() ?: return@runCatching "Nothing on Drive yet: sync once from the phone first."
    applySync(store, bytes, pull, push) { Drive.push(it) }
}.getOrElse { "Google Drive sync failed: ${it.message}" }

@androidx.compose.runtime.Composable
internal fun SyncChoiceCard() {
    var chosen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Drive.service) }
    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Heading("Sync service")
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.FilterChip(chosen == "telegram", { chosen = "telegram"; Drive.service = "telegram" }, { androidx.compose.material3.Text("Telegram") })
            androidx.compose.material3.FilterChip(chosen == "drive", { chosen = "drive"; Drive.service = "drive" }, { androidx.compose.material3.Text("Google Drive") })
        }
    }
}

/** Google Drive, as in the phone's Sync settings: key file, sign in, clear sync data. */
@androidx.compose.runtime.Composable
internal fun DriveCard() {
    var key by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Drive.hasKey) }
    var signed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Drive.signedIn) }
    var result by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Heading("Sync through Google Drive")
        androidx.compose.material3.Text(
            "Use the same Google key file as on the phone (a Desktop app key from your own Google Cloud project, with the Drive API on). " +
                "Load it, sign in once, and both keep one file in Drive.",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        )
        androidx.compose.material3.OutlinedButton(onClick = {
            val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Google key file (JSON)", java.awt.FileDialog.LOAD)
            dialog.isVisible = true
            val name = dialog.file
            if (name != null) {
                key = Drive.importKey(java.io.File(dialog.directory, name))
                result = if (key) "Key loaded. Now sign in." else "That is not a Desktop app key file"
            }
        }) { androidx.compose.material3.Text(if (key) "Replace the Google key file" else "Load the Google key file") }
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(enabled = key && !busy, onClick = {
                scope.launch { busy = true; result = "Waiting for the browser…"; result = runCatching { Drive.signIn() }.getOrElse { "Sign-in failed: ${it.message}" }; signed = Drive.signedIn; busy = false }
            }) { androidx.compose.material3.Text(if (signed) "Sign in again" else "Sign in") }
            androidx.compose.material3.OutlinedButton(enabled = signed && !busy, onClick = {
                scope.launch { busy = true; result = withContext(Dispatchers.IO) { runCatching { Drive.purge() }.getOrElse { "Failed: ${it.message}" } }; busy = false }
            }) { androidx.compose.material3.Text("Clear sync data from Google Drive") }
            androidx.compose.material3.OutlinedButton(enabled = signed, onClick = { Drive.signOut(); signed = false; result = "Signed out" }) { androidx.compose.material3.Text("Sign out") }
        }
        androidx.compose.material3.Text(if (signed) "Signed in" else "Not signed in", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        AutoSyncRow()
        result?.let { androidx.compose.material3.Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodySmall) }
    }
}
