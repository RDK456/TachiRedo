package app.tachiredo.doctor

import android.annotation.SuppressLint
import android.app.Application
import android.graphics.Bitmap
import android.webkit.WebView
import android.webkit.WebViewClient
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.net.URI
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

/**
 * Brings back a cover that no longer loads: the title's own page is opened in a hidden web view, as a browser would,
 * the picture the page shows for it is taken, and it is kept as the entry's cover. Run while the library updates.
 */
object CoverFixer {

    private const val RETRY_AFTER_MS = 7 * 24 * 60 * 60 * 1000L
    private const val PAGE_TIMEOUT_MS = 40_000L

    private val tried by lazy {
        Injekt.get<PreferenceStore>().getString(Preference.appStateKey("tachiredo_cover_tried"), "{}")
    }
    // shortcut: counted per app process, not per update; a process that lives for days gets no more repairs, restart to reset
    private const val MAX_REPAIRS_PER_RUN = 10
    private val repairs = java.util.concurrent.atomic.AtomicInteger()

    private fun onLowPower(): Boolean {
        val context = Injekt.get<Application>()
        val power = context.getSystemService(android.os.PowerManager::class.java)
        val battery = context.getSystemService(android.os.BatteryManager::class.java)
        val charging = battery.isCharging
        return !charging && (power.isPowerSaveMode || battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) < 25)
    }

    private val serializer = MapSerializer(Long.serializer(), Long.serializer())

    private fun attempts(): Map<Long, Long> =
        runCatching { Json.decodeFromString(serializer, tried.get()) }.getOrDefault(emptyMap())

    /** False while the last attempt for this entry is recent: a page that fails once will fail again tomorrow. */
    fun due(attempts: Map<Long, Long>, id: Long, now: Long) = (attempts[id] ?: 0L) + RETRY_AFTER_MS <= now

    private suspend fun loads(manga: Manga): Boolean = try {
        val request = ImageRequest.Builder(Injekt.get<Application>()).data(manga).memoryCachePolicy(CachePolicy.DISABLED).build()
        Injekt.get<Application>().imageLoader.execute(request) is SuccessResult
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        false
    }

    /** Whether the entry ends up with a cover that loads. Never throws: a cover must not fail a library update. */
    suspend fun repair(manga: Manga): Boolean {
        try {
            if (loads(manga)) return true
            val now = System.currentTimeMillis()
            if (!due(attempts(), manga.id, now)) return false
            // Opening pages is the costly part: not on a low battery or in battery saver, and only a few per run
            if (onLowPower() || repairs.get() >= MAX_REPAIRS_PER_RUN) return false
            repairs.incrementAndGet()
            tried.set(Json.encodeToString(serializer, attempts() + (manga.id to now)))

            return fromPage(manga) || fromOtherSources(manga)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logcat(LogPriority.WARN, e) { "Cover of ${manga.title} could not be fixed" }
            ActivityLog.add("Cover not fixed", manga.title, e.message.orEmpty())
            return false
        }
    }

    /**
     * Opens the title's own page in a hidden web view and keeps the picture the page shows as the cover. False when the
     * page shows none (the caller may try other sources).
     */
    suspend fun fromPage(manga: Manga): Boolean {
        val source = Injekt.get<SourceManager>().get(manga.source) as? HttpSource ?: return false
        val page = source.getMangaUrl(manga.toSManga())
        val found = withTimeoutOrNull(PAGE_TIMEOUT_MS) { coverFrom(page) } ?: return false
        val image = URI(page).resolve(found).toString()
        val headers = source.headers.newBuilder().set("Referer", page).build()
        source.client.newCall(GET(image, headers)).awaitSuccess().use { response ->
            check(response.header("Content-Type").orEmpty().startsWith("image")) { "Not a picture: $image" }
            Injekt.get<CoverCache>().setCustomCoverToCache(manga, response.body.byteStream())
        }
        Injekt.get<UpdateManga>().awaitUpdateCoverLastModified(manga.id)
        logcat(LogPriority.INFO) { "Cover of ${manga.title} fetched through a web view" }
        ActivityLog.add("Cover fixed", manga.title, "taken from the title's page")
        return true
    }

    /** The same title, under any of its names, on another source: its cover is taken. */
    private suspend fun fromOtherSources(manga: Manga): Boolean {
        val doctor = LibraryDoctor()
        val proposal = doctor.cover(manga, doctor.searchSources(emptyList()))
        if (proposal != null && proposal.apply()) {
            ActivityLog.add("Cover fixed", manga.title, "taken from ${proposal.source}")
            return true
        }
        ActivityLog.add("Cover not fixed", manga.title, "no cover on its page or on other sources; tried again in a week")
        return false
    }

    // The page's own claim of its picture, else the biggest picture that is taller than wide
    private const val FIND_COVER = """
        (function() {
            var m = document.querySelector('meta[property="og:image"],meta[name="twitter:image"]');
            if (m && m.content) return m.content;
            var best = null, area = 0;
            document.querySelectorAll('img').forEach(function(i) {
                var w = i.naturalWidth || i.width, h = i.naturalHeight || i.height;
                var s = i.currentSrc || i.src || i.getAttribute('data-src') || i.getAttribute('data-lazy-src');
                if (s && h >= w * 1.1 && w * h > area) { area = w * h; best = s; }
            });
            return best;
        })()
    """

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun coverFrom(page: String): String? = withContext(Dispatchers.Main) {
        val web = WebView(Injekt.get<Application>())
        try {
            web.setDefaultSettings()
            suspendCancellableCoroutine<Unit> { cont: CancellableContinuation<Unit> ->
                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) = Unit
                }
                web.loadUrl(page)
            }
            // Pictures that load late, and the short check some sites run before showing the page
            repeat(3) {
                delay(2_500)
                val answer = suspendCancellableCoroutine<String?> { cont ->
                    web.evaluateJavascript(FIND_COVER) { cont.resume(it) }
                }
                // evaluateJavascript hands back JSON: a quoted string, or null
                val url = runCatching { Json.decodeFromString<String?>(answer ?: "null") }.getOrNull()
                if (!url.isNullOrBlank() && !url.startsWith("data:")) return@withContext url
            }
            null
        } finally {
            web.stopLoading()
            web.destroy()
        }
    }
}
