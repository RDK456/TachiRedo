package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Sync through a WebDAV server, on the same file the phone keeps there: <address>/<folder>/backup.proto. */
object WebDav {
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    // The version of the file this PC last read or wrote; null means look again
    @Volatile
    internal var seen: String? = null

    /** Whether the server still holds what this PC last saw: one small request, so it can be asked often. */
    fun unchanged(): Boolean = seen != null && runCatching {
        http.newCall(request().head().build()).execute().use { it.isSuccessful && it.header("ETag") == seen }
    }.getOrDefault(false)

    // WebDAV and Cloudflare speak the same protocol, each with its own saved address and login
    internal val cloudflare get() = Drive.service == "cloudflare"
    internal fun key(name: String) = (if (cloudflare) "cloudflare_" else "webdav_") + name
    private val address: String get() {
        val typed = Options[key("url"), ""].trim().trimEnd('/')
        return if (cloudflare && typed.isNotEmpty() && !typed.startsWith("http")) "https://$typed" else typed
    }
    private val folder get() = if (cloudflare) "komikku" else Options["webdav_folder", "komikku"].trim().trim('/')

    // Not before the login is typed: syncing with an empty one would make it the owner of a new server
    val ready get() = address.startsWith("http") && Options[key("user"), ""].isNotBlank() && Options[key("password"), ""].isNotEmpty()

    private fun request(): Request.Builder {
        check(ready) { "Enter the server address (starting with http:// or https://), username and password first" }
        val url = address + (if (folder.isEmpty()) "" else "/$folder") + "/backup.proto"
        return Request.Builder().url(url).header("Authorization", Credentials.basic(Options[key("user"), ""].trim(), Options[key("password"), ""], Charsets.UTF_8))
    }

    /** The phone's file and its ETag, or null when there is none yet. */
    fun pull(): Pair<ByteArray, String?>? = http.newCall(request().build()).execute().use {
        if (it.code == 404) return null
        seen = it.header("ETag")
        check(it.isSuccessful) { if (it.code == 401) "wrong username or password" else "the server answered ${it.code}" }
        val bytes = it.body.bytes()
        if (bytes.isEmpty()) null else SyncCrypto.open(bytes, Options["sync_passphrase", ""]) to it.header("ETag")?.takeUnless { tag -> tag.startsWith("W/") }
    }

    /** A new server has no folder for the file yet; "already there" answers are fine. */
    fun makeFolder() {
        var path = address
        folder.split('/').filter { it.isNotEmpty() }.forEach {
            path += "/$it"
            http.newCall(request().url(path).method("MKCOL", null).build()).execute().close()
        }
    }

    /** Replaces the file, unless another device has written it since [etag] was read. */
    fun push(plain: ByteArray, etag: String?) {
        val body = SyncCrypto.seal(plain, Options["sync_passphrase", ""]).toRequestBody("application/octet-stream".toMediaType())
        val builder = request().put(body)
        if (etag != null) builder.header("If-Match", etag)
        http.newCall(builder.build()).execute().use {
            check(it.code != 412) { "another device synced just now, press Sync again" }
            check(it.isSuccessful) { "upload failed, the server answered ${it.code}" }
            seen = it.header("ETag")
        }
    }
}

internal fun syncWithWebDav(store: Store, pull: Boolean = true, push: Boolean = true): String = runCatching {
    val remote = WebDav.pull()
    if (remote != null) return@runCatching applySync(store, remote.first, pull, push) { WebDav.push(it, remote.second) }
    // An empty server: whichever device comes first starts the file, and that can be this PC
    if (!push) return@runCatching "Connected. The server is empty, so there is nothing to pull yet."
    var sent = false
    applySync(store, ByteArray(0), pull, push) { WebDav.makeFolder(); WebDav.push(it, null); sent = true }
    if (sent) "Connected. Sent this PC's library to the server." else "Connected. Nothing to send yet: this PC's library is empty."
}.getOrElse {
    WebDav.seen = null
    (if (WebDav.cloudflare) "Cloudflare" else "WebDAV") + " sync failed: " + if (it is kotlinx.serialization.SerializationException) "that address did not return a sync file, check the server address" else it.message
}

@Composable
internal fun WebDavCard() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val cloudflare = WebDav.cloudflare
        Heading(if (cloudflare) "Sync through Cloudflare" else "Sync through WebDAV")
        Text(if (cloudflare) "Type your server's address and the same username and password as on the phone. How to create the free server: github.com/RDK456/TachiRedo" else "Type the same address, username, password and folder as on the phone.", style = MaterialTheme.typography.bodySmall)
        @Composable
        fun field(key: String, label: String, default: String = "", secret: Boolean = false) {
            var value by remember { mutableStateOf(Options[key, default]) }
            OutlinedTextField(
                value, { value = it; Options.set(key, it) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            )
        }
        field(WebDav.key("url"), "Server address")
        field(WebDav.key("user"), "Username")
        field(WebDav.key("password"), "Password", secret = true)
        if (!cloudflare) field("webdav_folder", "Folder", "komikku")
        AutoSyncRow()
    }
}
