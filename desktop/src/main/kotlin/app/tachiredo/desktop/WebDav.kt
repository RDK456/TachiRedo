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

    val ready get() = Options["webdav_url", ""].trim().startsWith("http")

    private fun request(): Request.Builder {
        check(ready) { "Enter the WebDAV address first." }
        val folder = Options["webdav_folder", "komikku"].trim().trim('/')
        val url = Options["webdav_url", ""].trim().trimEnd('/') + (if (folder.isEmpty()) "" else "/$folder") + "/backup.proto"
        return Request.Builder().url(url).header("Authorization", Credentials.basic(Options["webdav_user", ""].trim(), Options["webdav_password", ""], Charsets.UTF_8))
    }

    /** The phone's file and its ETag, or null when there is none yet. */
    fun pull(): Pair<ByteArray, String?>? = http.newCall(request().build()).execute().use {
        if (it.code == 404) return null
        check(it.isSuccessful) { if (it.code == 401) "wrong username or password" else "the server answered ${it.code}" }
        val bytes = it.body.bytes()
        if (bytes.isEmpty()) null else SyncCrypto.open(bytes, Options["sync_passphrase", ""]) to it.header("ETag")?.takeUnless { tag -> tag.startsWith("W/") }
    }

    /** Replaces the file, unless another device has written it since [etag] was read. */
    fun push(plain: ByteArray, etag: String?) {
        val body = SyncCrypto.seal(plain, Options["sync_passphrase", ""]).toRequestBody("application/octet-stream".toMediaType())
        val builder = request().put(body)
        if (etag != null) builder.header("If-Match", etag)
        http.newCall(builder.build()).execute().use {
            check(it.code != 412) { "another device synced just now, press Sync again" }
            check(it.isSuccessful) { "upload failed, the server answered ${it.code}" }
        }
    }
}

internal fun syncWithWebDav(store: Store, pull: Boolean = true, push: Boolean = true): String = runCatching {
    val (bytes, etag) = WebDav.pull() ?: return@runCatching "Nothing on the server yet: sync once from the phone first."
    applySync(store, bytes, pull, push) { WebDav.push(it, etag) }
}.getOrElse { "WebDAV sync failed: ${it.message}" }

@Composable
internal fun WebDavCard() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("Sync through WebDAV")
        Text("Type the same address, username, password and folder as on the phone.", style = MaterialTheme.typography.bodySmall)
        @Composable
        fun field(key: String, label: String, default: String = "", secret: Boolean = false) {
            var value by remember { mutableStateOf(Options[key, default]) }
            OutlinedTextField(
                value, { value = it; Options.set(key, it) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            )
        }
        field("webdav_url", "Server address")
        field("webdav_user", "Username")
        field("webdav_password", "Password", secret = true)
        field("webdav_folder", "Folder", "komikku")
        AutoSyncRow()
    }
}
