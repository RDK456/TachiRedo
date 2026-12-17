package app.tachiredo.sync

import android.content.Context
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.data.sync.SyncManager.SyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.data.DatabaseHandler
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

/**
 * Sync without a button, for the services that can say cheaply whether their file changed (WebDAV, Cloudflare):
 * while the app is on screen it syncs when something changed here or another device wrote the file.
 */
object LiveSync {
    /** The version of the file this phone last read or wrote. */
    @Volatile
    var seen: String? = null

    /** A sync nobody asked for says nothing when it works. */
    @Volatile
    var quiet = false

    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
    private var job: Job? = null
    private var synced: Long? = null
    private var triedRemote: String? = null
    private var triedAt = 0L
    private var startedAt = 0L

    /** When a sync last went through; until one does after [startedAt], it is tried again. */
    @Volatile
    var succeededAt = 0L

    private fun service(preferences: SyncPreferences) = SyncService.fromInt(preferences.syncService.get())
        .takeIf { it == SyncService.WEB_DAV || it == SyncService.CLOUDFLARE }

    private suspend fun local(): Long = Injekt.get<DatabaseHandler>().let { db ->
        db.awaitOne { chaptersQueries.getModificationStamp() } + db.awaitOne { mangasQueries.getModificationStamp() }
    }

    private fun remote(preferences: SyncPreferences, service: SyncService): String? = runCatching {
        val server = preferences.server(service)
        val folder = server.folder.trim('/').let { if (it.isEmpty()) "" else "/$it" }
        val request = Request.Builder().url("${server.url}$folder/backup.proto").head()
            .header("Authorization", Credentials.basic(server.username, server.password)).build()
        http.newCall(request).execute().use { if (it.isSuccessful) it.header("ETag")?.trim('"') else null }
    }.getOrNull()

    fun start(context: Context, scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            val preferences: SyncPreferences = Injekt.get()
            while (isActive) {
                delay(8_000)
                val service = service(preferences) ?: continue
                if (SyncDataJob.isRunning(context)) continue
                runCatching {
                    val here = local()
                    val there = remote(preferences, service)
                    val newThere = there != null && there != seen &&
                        (there != triedRemote || System.currentTimeMillis() - triedAt > 120_000)
                    val now = System.currentTimeMillis()
                    val failed = startedAt > succeededAt && now - startedAt > 30_000
                    if (here != synced || newThere || failed) {
                        synced = here
                        startedAt = now
                        triedRemote = there
                        triedAt = System.currentTimeMillis()
                        SyncDataJob.startNow(context)
                    }
                }
            }
        }
    }

    /** Leaving the app: stop looking, but send what changed. */
    fun stop(context: Context, scope: CoroutineScope) {
        job?.cancel()
        job = null
        scope.launch(Dispatchers.IO) {
            if (service(Injekt.get()) == null) return@launch
            // A sync already running may have read the library before the last change
            var waited = 0
            while (SyncDataJob.isRunning(context) && waited++ < 30) delay(2_000)
            runCatching {
                val here = local()
                if (here != synced) {
                    synced = here
                    SyncDataJob.startNow(context)
                }
            }
        }
    }
}
