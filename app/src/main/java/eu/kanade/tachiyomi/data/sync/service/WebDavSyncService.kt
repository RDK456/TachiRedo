package eu.kanade.tachiyomi.data.sync.service

import android.content.Context
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.sync.SyncManager
import eu.kanade.tachiyomi.data.sync.SyncNotifier
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.PUT
import eu.kanade.tachiyomi.network.await
import exh.log.xLogD
import exh.log.xLogE
import exh.log.xLogI
import exh.log.xLogW
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.http.HttpStatus
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

class WebDavSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
    private val notifier: SyncNotifier,
    private val protoBuf: ProtoBuf = Injekt.get(),
) : SyncService(context, json, syncPreferences) {

    private class WebDavException(message: String?) : Exception(message)

    private companion object {
        const val WRONG_LOGIN = "Wrong username or password."
    }

    private val server = syncPreferences.server(SyncManager.SyncService.fromInt(syncPreferences.syncService.get()))
    private val url: String = server.url
    private val folder: String = server.folder.trim('/')
    private val username: String = server.username
    private val password: String = server.password
    private val credentials: String = Credentials.basic(username, password)

    private fun buildWebDavFileUrl(fileName: String = "backup.proto"): String {
        val cleanBase = url.trimEnd('/')
        return if (folder.isNotEmpty()) "$cleanBase/$folder/$fileName" else "$cleanBase/$fileName"
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .build()
    }

    private fun validateSettings(): Boolean {
        if (url.isEmpty() || !url.startsWith("http")) {
            notifier.showSyncError("The server address must start with http:// or https://, like http://192.168.1.5:8765")
            return false
        }
        if (username.isBlank() || password.isBlank()) {
            notifier.showSyncError("Username or password cannot be empty.")
            return false
        }
        return true
    }

    private suspend fun ensureFolderExists() {
        if (folder.isEmpty()) return
        if (!validateSettings()) return
        val baseUrl = url.trimEnd('/')
        val folderParts = folder.split('/').filter { it.isNotEmpty() }
        if (folderParts.isEmpty()) return

        var currentPath = baseUrl
        for (part in folderParts) {
            currentPath = "$currentPath/$part"
            if (!createSingleFolder(currentPath)) {
                throw WebDavException("Failed to create folder: $currentPath")
            }
        }
    }

    private suspend fun createSingleFolder(folderUrl: String): Boolean {
        val request = Request.Builder()
            .url(folderUrl)
            .method("MKCOL", null)
            .header("Authorization", credentials)
            .header("Content-Length", "0")
            .build()

        val response = client.newCall(request).await()
        val success = response.isSuccessful || response.code == 405 || response.code == 409
        response.close()
        if (response.code == 401 || response.code == 403) throw WebDavException(WRONG_LOGIN)
        return success
    }

    override suspend fun doSync(syncData: SyncData): Backup? {
        // Nothing was sent: returning the local backup here would be reported as a successful sync
        if (!validateSettings()) return null
        try {
            ensureFolderExists()
            val (remoteData, etag) = pullSyncData()

            val remoteBytes = remoteData?.backup?.let(::comparable)
            val finalSyncData = if (remoteData != null) {
                xLogD("Try update remote data with ETag(%s)", etag)
                mergeSyncData(syncData, remoteData)
            } else {
                xLogD("Try overwrite remote data with ETag(%s)", etag)
                syncData
            }

            // Writing back an identical file would make every other device sync again, forever
            val same = remoteBytes != null &&
                finalSyncData.backup?.let(::comparable).contentEquals(remoteBytes)
            if (!same) pushSyncData(finalSyncData, etag)
            app.tachiredo.sync.LiveSync.succeededAt = System.currentTimeMillis()
            return finalSyncData.backup
        } catch (e: Exception) {
            xLogE("WebDAV sync error:", e)
            notifier.showSyncError(e.message)
            return null
        }
    }

    /**
     * What decides whether a merged file is worth uploading. An automatic sync looks past what differs from device to
     * device without anyone having done anything (modification times, and settings, which the merge drops when both
     * sides have them), or two open phones keep rewriting each other's file. The Sync button compares everything.
     */
    private fun comparable(backup: Backup): ByteArray {
        val bytes = protoBuf.encodeToByteArray(Backup.serializer(), backup)
        if (!app.tachiredo.sync.LiveSync.quiet) return bytes
        // Decoded again, so that clearing the times does not touch the backup that is uploaded
        val compared = protoBuf.decodeFromByteArray(Backup.serializer(), bytes).copy(
            backupSources = emptyList(),
            backupPreferences = emptyList(),
            backupSourcePreferences = emptyList(),
        )
        compared.backupManga.forEach { manga ->
            manga.lastModifiedAt = 0
            manga.chapters.forEach { it.lastModifiedAt = 0 }
        }
        return protoBuf.encodeToByteArray(Backup.serializer(), compared)
    }

    // Always the whole file: this device's upload is only part of the library, so sending it without merging
    // (which a "304 Not Modified" would lead to) drops what the other devices put there.
    private suspend fun pullSyncData(): Pair<SyncData?, String> {
        if (!validateSettings()) return Pair(null, "")

        val headersBuilder = Headers.Builder().add("Authorization", credentials)

        val requestUrl = buildWebDavFileUrl()
        val request = GET(requestUrl, headers = headersBuilder.build())
        val response = client.newCall(request).await()

        return when (response.code) {
            HttpStatus.SC_NOT_FOUND -> Pair(null, "")
            401, 403 -> {
                response.close()
                throw WebDavException(WRONG_LOGIN)
            }
            else -> {
                if (response.isSuccessful) {
                    val newETag = response.headers["ETag"]?.trim('"') ?: ""
                    val bytes = response.body.byteStream().use { it.readBytes() }
                    if (bytes.isEmpty()) return Pair(null, "")
                    // A file that cannot be read stops the sync here, so that nothing is written over it
                    val plain = app.tachiredo.sync.SyncCrypto.open(bytes, syncPreferences.syncPassphrase.get())
                    val backup = try {
                        protoBuf.decodeFromByteArray(Backup.serializer(), plain)
                    } catch (_: IllegalArgumentException) {
                        throw WebDavException("That address did not return a sync file. Check the server address.")
                    }
                    app.tachiredo.sync.LiveSync.seen = newETag
                    Pair(SyncData(backup = backup), newETag)
                } else {
                    val body = response.body.string()
                    throw WebDavException("Failed to download: $body")
                }
            }
        }
    }

    private suspend fun pushSyncData(syncData: SyncData, eTag: String) {
        val backup = syncData.backup ?: return

        if (!validateSettings()) return

        val plain = protoBuf.encodeToByteArray(Backup.serializer(), backup)
        if (plain.isEmpty()) throw IllegalStateException(context.stringResource(MR.strings.empty_backup_error))
        val byteArray = app.tachiredo.sync.SyncCrypto.seal(plain, syncPreferences.syncPassphrase.get())

        val body = byteArray.toRequestBody("application/octet-stream".toMediaType())
        val headersBuilder = Headers.Builder().add("Authorization", credentials)
        if (eTag.isNotEmpty()) headersBuilder.add("If-Match", eTag)

        val requestUrl = buildWebDavFileUrl()
        val request = PUT(requestUrl, headers = headersBuilder.build(), body = body)
        val response = client.newCall(request).await()

        when {
            response.isSuccessful -> {
                val newETag = response.headers["ETag"]?.trim('"') ?: ""
                if (newETag.isNotEmpty()) {
                    syncPreferences.lastSyncEtag.set(newETag)
                    app.tachiredo.sync.LiveSync.seen = newETag
                }
                xLogI("WebDAV sync completed")
            }
            response.code == HttpStatus.SC_PRECONDITION_FAILED -> {
                val message = "Sync conflict detected. Another device may have updated the remote backup. " +
                    "Please retry syncing or check your WebDAV folder."
                xLogW(message)
                throw WebDavException(message)
            }
            else -> {
                val bodyStr = response.body.string()
                throw WebDavException("Upload failed: $bodyStr")
            }
        }
    }
}
