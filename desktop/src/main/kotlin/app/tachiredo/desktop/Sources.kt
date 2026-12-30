package app.tachiredo.desktop

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.brotli.BrotliInterceptor
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface
import org.koitharu.kotatsu.parsers.MangaLoaderContext
import org.koitharu.kotatsu.parsers.MangaParser
import org.koitharu.kotatsu.parsers.ParsersBundle
import org.koitharu.kotatsu.parsers.bitmap.Bitmap
import org.koitharu.kotatsu.parsers.bitmap.Rect
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.config.MangaSourceConfig
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.core.ParsersBundleImpl
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import org.jetbrains.skia.Rect as SkiaRect

/** Names the source a picture belongs to, so its headers can be put on. Never sent to the site. */
const val SOURCE_HEADER = "X-Tachiredo-Source"

/** The same number the phone app gives a source, which is how its sync file names one. */
fun sourceId(name: String): Long {
    val bytes = MessageDigest.getInstance("MD5").digest("kotatsu/$name/1".toByteArray())
    return (0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE
}

/** The Kotatsu parser library on a plain JVM. Sites that need a browser check do not work here. */
object Sources : MangaLoaderContext() {

    private val parserCache = ConcurrentHashMap<String, MangaParser>()

    @OptIn(DirectParsersAccess::class)
    override val parsers: ParsersBundle
        get() = ParsersBundleImpl

    override val cookieJar: CookieJar = MemoryCookies()

    /** Browser names that passed a site's check, by domain: the clearance only holds for the same name. */
    private val agents = ConcurrentHashMap<String, String>()

    internal fun allow(domain: String, pass: BrowserCheck.Pass) {
        agents[domain] = pass.agent
        pass.cookies.groupBy { it.domain }.forEach { (d, list) ->
            cookieJar.saveFromResponse(okhttp3.HttpUrl.Builder().scheme("https").host(d).build(), list)
        }
    }

    private fun passed(request: okhttp3.Request): okhttp3.Request {
        val host = request.url.host
        val agent = agents.entries.firstOrNull { host == it.key || host.endsWith("." + it.key) }?.value ?: return request
        return request.newBuilder().header("User-Agent", agent).build()
    }

    override val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            // Network options from Settings, read at each request so a change needs no restart
            .proxySelector(object : java.net.ProxySelector() {
                override fun select(uri: java.net.URI?): List<java.net.Proxy> {
                    val (host, port) = Options["proxy", ""].trim().split(':').let { it.getOrNull(0).orEmpty() to it.getOrNull(1)?.toIntOrNull() }
                    return if (host.isNotEmpty() && port != null && uri?.host != "127.0.0.1") listOf(java.net.Proxy(java.net.Proxy.Type.HTTP, java.net.InetSocketAddress.createUnresolved(host, port))) else listOf(java.net.Proxy.NO_PROXY)
                }
                override fun connectFailed(uri: java.net.URI?, address: java.net.SocketAddress?, failure: java.io.IOException?) {}
            })
            .addInterceptor { chain ->
                val agent = Options["user_agent", ""].trim()
                chain.proceed(passed(if (agent.isEmpty()) chain.request() else chain.request().newBuilder().header("User-Agent", agent).build()))
            }
            .addInterceptor(Suwayomi.auth)
            .addInterceptor(SourceInterceptor())
            .addInterceptor(Avif.interceptor)
            .addInterceptor(BrotliInterceptor)
            .build()
    }

    /** Text sources need a reader of their own, which this app does not have yet. */
    val all: List<ParserMangaSource> by lazy {
        parsers.sources
            .filter { !it.isBroken }
            .sortedBy { it.title.lowercase() }
    }

    /** Also the sources marked broken: the phone still lists them, and its titles should open here too. */
    fun named(name: String) = all.firstOrNull { it.name == name } ?: parsers.sources.firstOrNull { it.name == name }

    /** By the number the phone gives a source. */
    val byPhoneId by lazy { parsers.sources.associateBy { sourceId(it.name) } }

    /** Drops the parser kept for [name], so that the next use reads its settings again. */
    fun forget(name: String) { parserCache.remove(name) }

    fun parser(source: ParserMangaSource): MangaParser =
        parserCache.getOrPut(source.name) { newParserInstance(source) }

    private class SourceInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val incoming = chain.request()
            val source = incoming.tag(MangaSource::class.java) as? ParserMangaSource
                ?: incoming.header(SOURCE_HEADER)?.let(::named)
                ?: return chain.proceed(incoming)
            val parser = parser(source)
            val headers = incoming.headers.newBuilder().removeAll(SOURCE_HEADER)
            val own = parser.getRequestHeaders()
            own.names().forEach {
                if (incoming.header(it) == null || it.equals("User-Agent", true)) headers[it] = own[it]!!
            }
            if (incoming.header("Referer") == null && own["Referer"] == null) {
                headers["Referer"] = "https://${parser.domain}/"
            }
            if (headers["User-Agent"] == null) headers["User-Agent"] = getDefaultUserAgent()
            val request = incoming.newBuilder()
                .headers(headers.build())
                .tag(MangaSource::class.java, source)
                .build()
            return try {
                parser.intercept(RequestChain(chain, request))
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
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

    private class MemoryCookies : CookieJar {
        private val cookies = ConcurrentHashMap<String, Cookie>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookies.forEach { this.cookies["${it.domain}|${it.path}|${it.name}"] = it }
        }

        override fun loadForRequest(url: HttpUrl) = cookies.values.filter { it.matches(url) }
    }

    override fun getDefaultUserAgent() =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36"

    override fun getConfig(source: MangaSource): MangaSourceConfig = object : MangaSourceConfig {
        @Suppress("UNCHECKED_CAST")
        override fun <T> get(key: ConfigKey<T>): T {
            if (key is ConfigKey.Domain) Options["domain:${source.name}", ""].takeIf { it.isNotEmpty() }?.let { return it as T }
            return key.defaultValue
        }
    }

    override fun getPreferredLocales(): List<Locale> = listOf(Locale.getDefault())

    override suspend fun evaluateJs(script: String): String? = throw IOException("This source needs a browser")

    override suspend fun evaluateJs(baseUrl: String, script: String, timeout: Long): String? =
        throw IOException("This source needs a browser")

    override fun createBitmap(width: Int, height: Int): Bitmap = SkiaBitmap(width, height)

    /** Some sites serve their pages cut up: the parser puts the pieces back with this. */
    override fun redrawImageResponse(response: Response, redraw: (image: Bitmap) -> Bitmap): Response {
        val decoded = Image.makeFromEncoded(response.body.bytes())
        val source = SkiaBitmap(decoded.width, decoded.height)
        source.surface.canvas.drawImage(decoded, 0f, 0f)
        val result = redraw(source) as SkiaBitmap
        val data = result.surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 95)
            ?: throw IOException("Cannot write the image")
        return response.newBuilder().body(data.bytes.toResponseBody("image/jpeg".toMediaType())).build()
    }

    private class SkiaBitmap(override val width: Int, override val height: Int) : Bitmap {
        val surface = Surface.makeRasterN32Premul(width, height)

        override fun drawBitmap(sourceBitmap: Bitmap, src: Rect, dst: Rect) {
            surface.canvas.drawImageRect(
                (sourceBitmap as SkiaBitmap).surface.makeImageSnapshot(),
                src.toSkia(),
                dst.toSkia(),
            )
        }

        private fun Rect.toSkia() = SkiaRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    }
}
