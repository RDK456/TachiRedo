package app.tachiredo.parsers

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.ParsersApi
import org.koitharu.kotatsu.parsers.ParsersBundle
import org.koitharu.kotatsu.parsers.core.ParsersBundleImpl
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.IOException

/**
 * Keeps the built-in sources newer than the app itself, from the signed files Kotatsu-Redo publishes.
 *
 * What is downloaded is used from the next launch. Parsers that fail to load, or that the app does not survive
 * loading, are given up and the ones the app was built with take over again.
 */
@SuppressLint("ApplySharedPref")
object ParserUpdates {

    private const val BASE_URL = "https://github.com/Kotatsu-Redo/kotatsu-parsers-redo/releases/download/parsers-bundle"

    // The public half of the key Kotatsu-Redo signs its parsers with: whoever holds the other half can run code here
    private const val PUBLIC_KEY =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEA4WroqfxGfT+ObvS1ZrFVeTv3fV5kpS6j2CofE+USn0HsGaHAe0t70RdjBlNhOEDCyF8c" +
            "/49w4S2IXQYpU5paA=="

    private const val CHECK_EVERY_MS = 6 * 60 * 60 * 1000L
    private const val SURVIVED_AFTER_MS = 10_000L
    private const val MAX_ATTEMPTS = 2

    private const val ACTIVE = "active"
    private const val ATTEMPTS = "attempts"
    private const val REJECTED = "rejected"
    private const val LAST_CHECK = "last_check"

    private val app: Application by lazy { Injekt.get() }
    private val state by lazy { app.getSharedPreferences("tachiredo_parsers", Context.MODE_PRIVATE) }
    private val store by lazy {
        ParserBundleStore(File(app.filesDir, "parsers"), ParsersManifest.readKey(PUBLIC_KEY), app.classLoader)
    }
    private val mutex = Mutex()

    @OptIn(DirectParsersAccess::class)
    private val builtIn: ParsersBundle get() = ParsersBundleImpl

    val enabled by lazy { Injekt.get<PreferenceStore>().getBoolean("tachiredo_parser_updates", true) }

    /** Before Android 8 no parsers are published. */
    val isSupported get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    var inUse: String = ""
        private set

    /** The parsers to run with. Called once per launch, and starts looking for newer ones. */
    fun startup(): ParsersBundle {
        val bundle = if (isSupported && enabled.get()) loadKept() ?: builtIn else builtIn
        inUse = bundle.revision
        if (isSupported && enabled.get()) {
            launchIO {
                val unmetered = app.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == false
                if (unmetered && System.currentTimeMillis() - state.getLong(LAST_CHECK, 0) > CHECK_EVERY_MS) {
                    runCatching { check() }.onFailure { logcat(LogPriority.WARN, it) { "Parser update failed" } }
                }
            }
        }
        return bundle
    }

    private fun loadKept(): ParsersBundle? {
        val version = state.getLong(ACTIVE, 0)
        // An app update can bring parsers newer than the downloaded ones
        if (version <= builtIn.version) return null
        val attempts = state.getInt(ATTEMPTS, 0)
        if (attempts >= MAX_ATTEMPTS) {
            reject(version)
            return null
        }
        // Written through before the code runs, so a crash while loading is counted
        state.edit().putInt(ATTEMPTS, attempts + 1).commit()
        return try {
            store.load(version).also {
                Handler(Looper.getMainLooper()).postDelayed({ state.edit { putInt(ATTEMPTS, 0) } }, SURVIVED_AFTER_MS)
            }
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e) { "Downloaded parsers cannot be loaded" }
            reject(version)
            null
        }
    }

    private fun reject(version: Long) {
        state.edit(commit = true) {
            putStringSet(REJECTED, state.getStringSet(REJECTED, null).orEmpty() + version.toString())
            remove(ACTIVE)
            remove(ATTEMPTS)
        }
    }

    /**
     * Downloads newer parsers if there are any.
     *
     * @return the revision that will be used from the next launch, or null if there is nothing newer
     * @throws IOException if they cannot be fetched or trusted
     */
    suspend fun check(): String? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val client = Injekt.get<NetworkHelper>().client
            state.edit { putLong(LAST_CHECK, System.currentTimeMillis()) }
            val envelope = client.newCall(GET("$BASE_URL/parsers-v${ParsersApi.VERSION}.json")).awaitSuccess().use {
                val source = it.body.source()
                if (source.request(ParsersManifest.MAX_ENVELOPE_SIZE + 1L)) throw IOException("Not a manifest")
                source.readByteArray()
            }
            val manifest = store.readManifest(envelope)
            val current = maxOf(builtIn.version, state.getLong(ACTIVE, 0))
            val wanted = manifest.api == ParsersApi.VERSION &&
                manifest.minSdk <= Build.VERSION.SDK_INT &&
                // Never back to older ones
                manifest.version > current &&
                manifest.version.toString() !in state.getStringSet(REJECTED, null).orEmpty()
            if (!wanted) return@withContext null

            val archive = store.newDownloadFile()
            try {
                client.newCall(GET("$BASE_URL/${manifest.file}")).awaitSuccess().use { response ->
                    val source = response.body.source()
                    if (source.request(manifest.size + 1)) throw IOException("The parsers are larger than said")
                    archive.writeBytes(source.readByteArray())
                }
                store.install(envelope, archive)
            } finally {
                archive.delete()
            }
            state.edit(commit = true) {
                putLong(ACTIVE, manifest.version)
                putInt(ATTEMPTS, 0)
            }
            store.deleteAllExcept(manifest.version)
            manifest.revision
        }
    }
}
