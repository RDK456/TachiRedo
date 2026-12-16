package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.MessageDigest
import java.util.Base64

/**
 * The PC as the sync server for phones on the same Wi-Fi: just enough WebDAV (GET, PUT, MKCOL on one file) for the
 * phone app's WebDAV sync to talk to. No cloud and no account.
 */
internal class SyncServer(
    private val file: File,
    private val password: String,
    private val outgoing: (ByteArray) -> ByteArray,
    private val arrived: (ByteArray) -> Unit,
) {
    private var server: HttpServer? = null
    val port get() = server?.address?.port ?: 0

    fun start(port: Int) {
        val s = HttpServer.create(InetSocketAddress(port), 0)
        s.createContext("/") { exchange ->
            try {
                handle(exchange)
            } catch (e: Exception) {
                runCatching { exchange.sendResponseHeaders(500, -1) }
            } finally {
                exchange.close()
            }
        }
        s.start()
        server = s
    }

    fun stop() { server?.stop(0); server = null }

    private fun etag(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun current(): ByteArray? = file.takeIf { it.exists() }?.readBytes()?.let(outgoing)

    @Synchronized
    private fun handle(x: HttpExchange) {
        val expected = "Basic " + Base64.getEncoder().encodeToString("tachiredo:$password".toByteArray())
        val given = x.requestHeaders.getFirst("Authorization").orEmpty()
        if (!MessageDigest.isEqual(expected.toByteArray(), given.toByteArray())) {
            x.responseHeaders.add("WWW-Authenticate", "Basic realm=\"TachiRedo\"")
            return x.sendResponseHeaders(401, -1)
        }
        if (x.requestMethod == "MKCOL") return x.sendResponseHeaders(405, -1)
        // One file is served, whatever the folder: nothing else on the disk can be asked for
        if (!x.requestURI.path.endsWith("/backup.proto")) return x.sendResponseHeaders(404, -1)
        when (x.requestMethod) {
            "GET" -> {
                val bytes = current() ?: return x.sendResponseHeaders(404, -1)
                x.responseHeaders.add("ETag", etag(file.readBytes()))
                x.sendResponseHeaders(200, bytes.size.toLong())
                x.responseBody.write(bytes)
            }
            "PUT" -> {
                val match = x.requestHeaders.getFirst("If-Match")?.trim('"')
                val stored = file.takeIf { it.exists() }?.readBytes()
                if (match != null && (stored == null || match != etag(stored))) return x.sendResponseHeaders(412, -1)
                val body = x.requestBody.readNBytes(256 * 1024 * 1024)
                if (body.isEmpty()) return x.sendResponseHeaders(400, -1)
                arrived(body)
                file.parentFile.mkdirs()
                val part = File(file.parentFile, file.name + ".part")
                part.writeBytes(body)
                java.nio.file.Files.move(part.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                x.responseHeaders.add("ETag", etag(body))
                x.sendResponseHeaders(201, -1)
            }
            else -> x.sendResponseHeaders(405, -1)
        }
    }
}

internal object HomeServer {
    // The first one that is free: another program may hold 8765
    private val PORTS = listOf(8765, 38765, 48765)
    private var server: SyncServer? = null
    var running by mutableStateOf(false)
        private set
    var problem by mutableStateOf("")
        private set

    fun password(): String = Options["home_server_password", ""].ifEmpty {
        val random = java.security.SecureRandom()
        val letters = "abcdefghjkmnpqrstuvwxyz23456789"
        String(CharArray(12) { letters[random.nextInt(letters.length)] }).also { Options.set("home_server_password", it) }
    }

    fun addresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.toList() }
            .filter { it is java.net.Inet4Address && it.isSiteLocalAddress }
            .map { "http://${it.hostAddress}:${server?.port}" }
    }.getOrDefault(emptyList())

    fun startIfOn(store: Store) { if (Options["home_server", "off"] == "on") start(store) }

    fun start(store: Store) {
        if (server != null) return
        fun pass() = Options["sync_passphrase", ""]
        val s = SyncServer(
            File(Store.dataDir(), "home-sync/backup.proto"), password(),
            outgoing = { stored ->
                val written = writeBack(SyncCrypto.open(stored, pass()), store.entries, ::phoneSourceId, System.currentTimeMillis() / 1000).first
                SyncCrypto.seal(written, pass())
            },
            arrived = { body ->
                // Throws for a file this PC cannot read, so it is never stored
                val byId = Sources.all.associateBy { sourceId(it.name) }
                val (all, _) = importBackup(SyncCrypto.open(body, pass()), store.entries) { byId[it]?.name ?: Suwayomi.nameFor(it) }
                store.replace(all)
            },
        )
        var failure: Throwable? = null
        server = s.takeIf { PORTS.any { port -> runCatching { s.start(port) }.onFailure { failure = it }.isSuccess } }
        problem = if (server != null) "" else "Could not start: ${failure?.message}"
        running = server != null
    }

    fun stop() { server?.stop(); server = null; running = false }
}

@Composable
internal fun PrivateSyncSettings(store: Store) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Encrypt sync")
        Text("Optional. Type the same passphrase here and on every phone (Settings, Data and storage, Sync). If it is lost, the sync file cannot be read.", style = MaterialTheme.typography.bodySmall)
        var typed by remember { mutableStateOf(Options["sync_passphrase", ""]) }
        var saved by remember { mutableStateOf(typed) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(typed, { typed = it }, Modifier.width(360.dp), singleLine = true, label = { Text("Sync passphrase") }, visualTransformation = PasswordVisualTransformation())
            Button({ Options.set("sync_passphrase", typed); saved = typed }, enabled = typed != saved) { Text("Save") }
        }
        Heading("Sync over Wi-Fi, no cloud")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("This PC is the sync server")
                Text("Phones on the same Wi-Fi sync with it while this app is open. Windows may ask to allow it on private networks.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(HomeServer.running, { on ->
                Options.set("home_server", if (on) "on" else "off")
                if (on) HomeServer.start(store) else HomeServer.stop()
            })
        }
        if (HomeServer.problem.isNotEmpty()) Text(HomeServer.problem, color = MaterialTheme.colorScheme.error)
        if (HomeServer.running) SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("On the phone choose Sync, WebDAV, and fill in:")
                Text("URL: " + HomeServer.addresses().joinToString("  or  ").ifEmpty { "connect this PC to Wi-Fi first" })
                Text("Username: tachiredo")
                Text("Password: " + HomeServer.password())
            }
        }
    }
}
