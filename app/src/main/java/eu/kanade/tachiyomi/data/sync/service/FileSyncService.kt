package eu.kanade.tachiyomi.data.sync.service

import android.content.Context
import android.net.Uri
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.sync.SyncNotifier
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.cancellation.CancellationException

/**
 * Syncs through one file the user picked, in Google Drive or any other app that offers its files to the system
 * picker. That app holds the account, so no key and no sign-in are needed here.
 */
class FileSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
    private val notifier: SyncNotifier,
    private val protoBuf: ProtoBuf = Injekt.get(),
) : SyncService(context, json, syncPreferences) {

    override suspend fun doSync(syncData: SyncData): Backup? = try {
        val file = Uri.parse(syncPreferences.syncFile.get())
        val remote = context.contentResolver.openInputStream(file)!!.use { it.readBytes() }
        // A file that cannot be read as sync data stops the sync here, so that nothing is written over it
        val merged = if (remote.isEmpty()) {
            syncData
        } else {
            val plain = app.tachiredo.sync.SyncCrypto.open(remote, syncPreferences.syncPassphrase.get())
            val backup = protoBuf.decodeFromByteArray(Backup.serializer(), plain)
            mergeSyncData(syncData, SyncData(backup = backup))
        }
        merged.backup?.let { backup ->
            val bytes = app.tachiredo.sync.SyncCrypto.seal(
                protoBuf.encodeToByteArray(Backup.serializer(), backup),
                syncPreferences.syncPassphrase.get(),
            )
            // "wt" empties the file first: not every app does that on its own
            context.contentResolver.openOutputStream(file, "wt")!!.use { it.write(bytes) }
        }
        merged.backup
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        logcat(LogPriority.ERROR, e) { "File sync failed" }
        notifier.showSyncError("Could not sync through the file: ${e.message}")
        null
    }
}
