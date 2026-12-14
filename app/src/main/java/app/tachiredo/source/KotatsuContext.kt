package app.tachiredo.source

import android.annotation.SuppressLint
import android.app.Application
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.graphics.createBitmap
import androidx.core.os.LocaleListCompat
import app.tachiredo.parsers.ParserUpdates
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.MangaLoaderContext
import org.koitharu.kotatsu.parsers.MangaParser
import org.koitharu.kotatsu.parsers.ParsersBundle
import org.koitharu.kotatsu.parsers.bitmap.Bitmap
import org.koitharu.kotatsu.parsers.bitmap.Rect
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.config.MangaSourceConfig
import org.koitharu.kotatsu.parsers.core.ParsersBundleImpl
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.webview.InterceptedRequest
import org.koitharu.kotatsu.parsers.webview.InterceptionConfig
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import android.graphics.Bitmap as AndroidBitmap
import android.graphics.Rect as AndroidRect

/** Runs the Kotatsu parser library on top of this app's network stack and WebView. */
object KotatsuContext : MangaLoaderContext() {

    private val app: Application by lazy { Injekt.get() }
    private val network: NetworkHelper by lazy { Injekt.get() }
    private val parserCache = ConcurrentHashMap<String, MangaParser>()

    // The app's own parsers, or newer downloaded ones; unit tests have no app to look in
    @OptIn(DirectParsersAccess::class)
    override val parsers: ParsersBundle by lazy {
        runCatching { ParserUpdates.startup() }.getOrElse { ParsersBundleImpl }
    }

    override val cookieJar: CookieJar
        get() = network.cookieJar

    override val httpClient: OkHttpClient by lazy { clientFor(null) }

    fun parser(source: ParserMangaSource): MangaParser =
        parserCache.getOrPut(source.name) { newParserInstance(source) }

    /** [source] is null for the parsers' own requests, which carry their source as a request tag. */
    fun clientFor(source: ParserMangaSource?): OkHttpClient {
        val builder = network.client.newBuilder()
        // First in the chain, so the Cloudflare solver sees the same headers the site does.
        builder.interceptors().add(0, SourceInterceptor(source))
        return builder.build()
    }

    private class SourceInterceptor(private val fixed: ParserMangaSource?) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val source = fixed ?: request.tag(MangaSource::class.java) as? ParserMangaSource
                ?: return chain.proceed(request)
            val parser = parser(source)
            val headers = request.headers.newBuilder()
            val own = parser.getRequestHeaders()
            own.names().forEach { name ->
                // The app's default User-Agent is already there by now; the parser's one wins.
                if (request.header(name) == null || name.equals("User-Agent", true)) {
                    headers[name] = own[name]!!
                }
            }
            if (request.header("Referer") == null && own["Referer"] == null) {
                headers["Referer"] = "https://${parser.domain}/"
            }
            val rewritten = request.newBuilder()
                .headers(headers.build())
                .tag(MangaSource::class.java, source)
                .build()
            return try {
                parser.intercept(RequestChain(chain, rewritten))
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                // OkHttp only allows IOException out of an interceptor
                throw IOException(e.message, e)
            }
        }
    }

    private class RequestChain(
        private val delegate: Interceptor.Chain,
        private val request: Request,
    ) : Interceptor.Chain by delegate {
        override fun request() = request
    }

    override fun getDefaultUserAgent(): String = network.defaultUserAgentProvider()

    override fun getConfig(source: MangaSource): MangaSourceConfig = SourceConfig(source.name)

    private class SourceConfig(private val name: String) : MangaSourceConfig {
        @Suppress("UNCHECKED_CAST")
        override fun <T> get(key: ConfigKey<T>): T {
            // Same file Komikku's source settings screen writes to
            val prefs = app.getSharedPreferences("source_${kotatsuId(name)}", 0)
            return when (key) {
                is ConfigKey.Domain -> prefs.getString(key.key, null)
                    ?.trim()?.removePrefix("https://")?.removePrefix("http://")?.trimEnd('/')
                    ?.takeIf { it.isNotEmpty() && it.all { c -> c.code in 0x21..0x7e && c != '/' } }
                    ?: key.defaultValue
                is ConfigKey.UserAgent -> prefs.getString(key.key, null)
                    ?.filter { it.code in 0x20..0x7e }?.trim()?.takeIf { it.isNotEmpty() }
                    ?: key.defaultValue
                is ConfigKey.ShowSuspiciousContent -> prefs.getBoolean(key.key, key.defaultValue)
                is ConfigKey.SplitByTranslations -> prefs.getBoolean(key.key, key.defaultValue)
                is ConfigKey.DisableUpdateChecking -> key.defaultValue
                is ConfigKey.InterceptCloudflare -> prefs.getBoolean(key.key, key.defaultValue)
                is ConfigKey.PreferredImageServer ->
                    prefs.getString(key.key, key.defaultValue)?.takeIf { it.isNotEmpty() }
            } as T
        }
    }

    override fun encodeBase64(data: ByteArray): String = Base64.encodeToString(data, Base64.NO_WRAP)

    override fun decodeBase64(data: String): ByteArray = Base64.decode(data, Base64.DEFAULT)

    override fun getPreferredLocales(): List<Locale> {
        val list = LocaleListCompat.getAdjustedDefault()
        return List(list.size()) { list[it]!! }
    }

    override fun requestBrowserAction(parser: MangaParser, url: String): Nothing {
        throw IOException("This source needs a browser check: open it in WebView, then retry ($url)")
    }

    // region images

    override fun createBitmap(width: Int, height: Int): Bitmap =
        ParserBitmap(createBitmap(width, height, AndroidBitmap.Config.ARGB_8888))

    override fun redrawImageResponse(response: Response, redraw: (image: Bitmap) -> Bitmap): Response {
        val bytes = response.body.bytes()
        val options = BitmapFactory.Options().apply { inMutable = true }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw IOException("Cannot decode image")
        val result = redraw(ParserBitmap(decoded)) as ParserBitmap
        val buffer = Buffer()
        result.bitmap.compress(AndroidBitmap.CompressFormat.JPEG, 95, buffer.outputStream())
        if (result.bitmap !== decoded) result.bitmap.recycle()
        decoded.recycle()
        return response.newBuilder()
            .body(buffer.asResponseBody("image/jpeg".toMediaType()))
            .build()
    }

    private class ParserBitmap(val bitmap: AndroidBitmap) : Bitmap {
        private val canvas by lazy { Canvas(bitmap) }
        override val width get() = bitmap.width
        override val height get() = bitmap.height
        override fun drawBitmap(sourceBitmap: Bitmap, src: Rect, dst: Rect) {
            canvas.drawBitmap((sourceBitmap as ParserBitmap).bitmap, src.toAndroid(), dst.toAndroid(), null)
        }

        private fun Rect.toAndroid() = AndroidRect(left, top, right, bottom)
    }

    // endregion

    // region webview

    private val webViewMutex = Mutex()

    @Deprecated("Provide a base url")
    override suspend fun evaluateJs(script: String): String? = evaluateJs("", script, 10_000L)

    override suspend fun evaluateJs(baseUrl: String, script: String, timeout: Long): String? =
        withWebView { webView ->
            if (baseUrl.isNotEmpty()) {
                webView.webViewClient = WebViewClient()
                webView.loadUrl(baseUrl)
            }
            withTimeoutOrNull(timeout) {
                var result: String? = null
                while (result == null) {
                    if (baseUrl.isNotEmpty()) kotlinx.coroutines.delay(500)
                    result = webView.evaluate(script)
                    if (baseUrl.isEmpty()) break
                }
                result
            }
        }

    override suspend fun interceptWebViewRequests(
        url: String,
        interceptorScript: String,
        timeout: Long,
    ): List<InterceptedRequest> =
        interceptWebViewRequests(url, InterceptionConfig(timeoutMs = timeout, filterScript = interceptorScript))

    override suspend fun interceptWebViewRequests(
        url: String,
        config: InterceptionConfig,
    ): List<InterceptedRequest> {
        // Parsers only ever filter with `url.includes('x') && ... || ...`
        val clauses = config.filterScript?.substringAfterLast("return", "")?.split("||").orEmpty()
            .map { clause -> INCLUDES.findAll(clause).map { it.groupValues[2] }.toList() }
            .filter { it.isNotEmpty() }
        return capture(url, config.timeoutMs, config.maxRequests, config.pageScript) { requestUrl ->
            (config.urlPattern?.containsMatchIn(requestUrl) ?: true) &&
                (clauses.isEmpty() || clauses.any { needles -> needles.all { it in requestUrl } })
        }
    }

    override suspend fun captureWebViewUrls(pageUrl: String, urlPattern: Regex, timeout: Long): List<String> =
        capture(pageUrl, timeout, 1, null) { urlPattern.containsMatchIn(it) }.map { it.url }

    private suspend fun capture(
        pageUrl: String,
        timeout: Long,
        max: Int,
        pageScript: String?,
        matches: (String) -> Boolean,
    ): List<InterceptedRequest> {
        val captured = Collections.synchronizedList(mutableListOf<InterceptedRequest>())
        withWebView { webView ->
            webView.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest,
                ): WebResourceResponse? {
                    val requestUrl = request.url.toString()
                    if (captured.size < max && matches(requestUrl)) {
                        captured.add(
                            InterceptedRequest(
                                url = requestUrl,
                                method = request.method,
                                headers = request.requestHeaders,
                                timestamp = System.currentTimeMillis(),
                                body = null,
                            ),
                        )
                    }
                    return null
                }
            }
            webView.loadUrl(pageUrl)
            withTimeoutOrNull(timeout) {
                while (captured.size < max) {
                    kotlinx.coroutines.delay(250)
                    pageScript?.let { webView.evaluateJavascript(it, null) }
                }
            }
        }
        return captured.toList()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun <T> withWebView(block: suspend (WebView) -> T): T = webViewMutex.withLock {
        withContext(Dispatchers.Main) {
            val webView = WebView(app)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.userAgentString = getDefaultUserAgent()
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
            try {
                block(webView)
            } finally {
                Handler(Looper.getMainLooper()).post { webView.destroy() }
            }
        }
    }

    private suspend fun WebView.evaluate(script: String): String? = suspendCancellableCoroutine { cont ->
        evaluateJavascript(script) { result ->
            if (cont.isActive) cont.resume(result?.takeUnless { it == "null" })
        }
    }

    private val INCLUDES = Regex("""url\.includes\(\s*(['"])(.*?)\1\s*\)""")

    // endregion
}
