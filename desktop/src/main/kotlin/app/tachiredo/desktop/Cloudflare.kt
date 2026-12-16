package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File

/**
 * A site's browser check is done by the user, in an Edge window with a profile of its own. Once the site has handed
 * out its clearance cookie, that cookie and the browser's name are used for this app's requests to the site.
 */
internal object BrowserCheck {
    class Pass(val cookies: List<Cookie>, val agent: String)

    private fun edge() = listOfNotNull(System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles"))
        .map { File(it, "Microsoft/Edge/Application/msedge.exe") }.firstOrNull { it.exists() }

    /** The clearance and its companions for [domain] out of a Storage.getCookies answer; empty until the check is passed. */
    fun cookiesFor(answer: String, domain: String): List<Cookie> {
        val all = Json.parseToJsonElement(answer).jsonObject["result"]?.jsonObject?.get("cookies")?.jsonArray.orEmpty()
        val mine = all.map { it.jsonObject }.filter {
            val d = it["domain"]!!.jsonPrimitive.content.removePrefix(".")
            domain == d || domain.endsWith(".$d")
        }
        if (mine.none { it["name"]!!.jsonPrimitive.content == "cf_clearance" }) return emptyList()
        return mine.map {
            Cookie.Builder().name(it["name"]!!.jsonPrimitive.content).value(it["value"]!!.jsonPrimitive.content)
                .domain(it["domain"]!!.jsonPrimitive.content.removePrefix(".")).path("/").build()
        }
    }

    private suspend fun ask(socket: String, method: String): String {
        val reply = CompletableDeferred<String>()
        val ws = OkHttpClient().newWebSocket(Request.Builder().url(socket).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("{\"id\":1,\"method\":\"$method\"}")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                reply.complete(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                reply.completeExceptionally(t)
            }
        })
        return try { withTimeout(5_000) { reply.await() } } finally { ws.cancel() }
    }

    suspend fun run(domain: String): Pass = withContext(Dispatchers.IO) {
        val exe = edge() ?: error("Microsoft Edge was not found on this PC")
        val profile = File(Store.dataDir(), "browser-check").also { it.mkdirs() }
        val portFile = File(profile, "DevToolsActivePort").also { it.delete() }
        val process = ProcessBuilder(exe.path, "--user-data-dir=${profile.absolutePath}", "--remote-debugging-port=0", "--no-first-run", "--new-window", "https://$domain/").start()
        try {
            val lines = withTimeout(20_000) {
                var found: List<String>? = null
                while (found == null) {
                    found = runCatching { portFile.readLines() }.getOrNull()?.takeIf { it.size >= 2 }
                    if (found == null) delay(300)
                }
                found
            }
            val socket = "ws://127.0.0.1:${lines[0]}${lines[1]}"
            withTimeout(180_000) {
                var pass: Pass? = null
                while (pass == null) {
                    delay(1_500)
                    val answer = runCatching { ask(socket, "Storage.getCookies") }.getOrElse { error("The browser window was closed before the check was done") }
                    val cookies = cookiesFor(answer, domain)
                    if (cookies.isNotEmpty()) {
                        val agent = Json.parseToJsonElement(ask(socket, "Browser.getVersion")).jsonObject["result"]!!.jsonObject["userAgent"]!!.jsonPrimitive.content
                        pass = Pass(cookies, agent)
                    }
                }
                pass
            }
        } finally {
            process.descendants().forEach { it.destroy() }
            process.destroy()
        }
    }
}

@Composable
internal fun BrowserCheckButton(source: String) {
    val domain = remember(source) { Sources.named(source)?.let { runCatching { Sources.parser(it).domain }.getOrNull() } } ?: return
    val scope = rememberCoroutineScope()
    var message by remember(source) { mutableStateOf<String?>(null) }
    var busy by remember(source) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(enabled = !busy, onClick = {
            busy = true
            message = "Finish the check in the window that opened. It closes by itself."
            scope.launch {
                message = runCatching { Sources.allow(domain, BrowserCheck.run(domain)) }
                    .fold({ "Done. Press Try again." }, { "Not done: ${it.message}" })
                busy = false
            }
        }) { Text("Site asks for a browser check? Open it") }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
