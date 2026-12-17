package eu.kanade.domain.sync

import eu.kanade.domain.sync.models.SyncSettings
import eu.kanade.tachiyomi.data.sync.SyncManager
import eu.kanade.tachiyomi.data.sync.models.SyncTriggerOptions
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import java.util.UUID

class SyncPreferences(
    private val preferenceStore: PreferenceStore,
) {
    val clientHost: Preference<String> = preferenceStore.getString("connection_sync_client_host", "https://sync.tachiyomi.org")
    val clientAPIKey: Preference<String> = preferenceStore.getString("connection_sync_client_api_key", "")
    val lastSyncTimestamp: Preference<Long> = preferenceStore.getLong(Preference.appStateKey("last_sync_timestamp"), 0L)

    val lastSyncEtag: Preference<String> = preferenceStore.getString("sync_etag", "")

    val syncInterval: Preference<Int> = preferenceStore.getInt("sync_interval", 0)
    val syncService: Preference<Int> = preferenceStore.getInt("sync_service", 0)

    // KMK -->
    val webDavUrl: Preference<String> = preferenceStore.getString("connection_webdav_url", "")
    val webDavUsername: Preference<String> = preferenceStore.getString("connection_webdav_username", "")
    val webDavPassword: Preference<String> = preferenceStore.getString("connection_webdav_password", "")
    val webDavFolder: Preference<String> = preferenceStore.getString("connection_webdav_folder", "komikku")
    // KMK <--

    val cloudflareUrl: Preference<String> = preferenceStore.getString(Preference.appStateKey("connection_cloudflare_url"), "")
    val cloudflareUsername: Preference<String> = preferenceStore.getString(Preference.appStateKey("connection_cloudflare_username"), "")
    val cloudflarePassword: Preference<String> = preferenceStore.getString(Preference.appStateKey("connection_cloudflare_password"), "")

    class Server(val url: String, val folder: String, val username: String, val password: String)

    fun server(service: SyncManager.SyncService): Server = if (service == SyncManager.SyncService.CLOUDFLARE) {
        // Cloudflare addresses are always https, so the scheme need not be typed
        val typed = cloudflareUrl.get().trim().trimEnd('/')
        val url = if (typed.isEmpty() || typed.startsWith("http")) typed else "https://$typed"
        Server(url, "komikku", cloudflareUsername.get().trim(), cloudflarePassword.get())
    } else {
        Server(webDavUrl.get().trim().trimEnd('/'), webDavFolder.get(), webDavUsername.get().trim(), webDavPassword.get())
    }

    /** The sync file picked in Google Drive or elsewhere. The right to it belongs to this device alone. */
    // Kept out of backups (and so out of sync): the token is a secret
    val syncPassphrase: Preference<String> = preferenceStore.getString(Preference.appStateKey("tachiredo_sync_passphrase"), "")

    val telegramToken: Preference<String> = preferenceStore.getString(Preference.appStateKey("telegram_token"), "")
    /** What the last sync did, in words: shown under "Last synchronization" so it is clear what came in and what went out. */
    val lastSyncNote: Preference<String> = preferenceStore.getString(Preference.appStateKey("last_sync_note"), "")

    val telegramChat: Preference<String> = preferenceStore.getString(Preference.appStateKey("telegram_chat"), "")
    val syncFile: Preference<String> = preferenceStore.getString(Preference.appStateKey("sync_file"), "")

    val googleDriveAccessToken: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("connection_google_drive_access_token"),
        "",
    )

    val googleDriveRefreshToken: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("connection_google_drive_refresh_token"),
        "",
    )

    fun uniqueDeviceID(): String {
        val uniqueIDPreference = preferenceStore.getString(Preference.appStateKey("unique_device_id"), "")

        // Retrieve the current value of the preference
        var uniqueID = uniqueIDPreference.get()
        if (uniqueID.isBlank()) {
            uniqueID = UUID.randomUUID().toString()
            uniqueIDPreference.set(uniqueID)
        }

        return uniqueID
    }

    fun isSyncEnabled(): Boolean {
        return syncService.get() != SyncManager.SyncService.NONE.value
    }

    fun getSyncSettings(): SyncSettings {
        return SyncSettings(
            libraryEntries = preferenceStore.getBoolean("sync_library_entries", true).get(),
            categories = preferenceStore.getBoolean("sync_categories", true).get(),
            chapters = preferenceStore.getBoolean("sync_chapters", true).get(),
            tracking = preferenceStore.getBoolean("sync_tracking", true).get(),
            history = preferenceStore.getBoolean("sync_history", true).get(),
            appSettings = preferenceStore.getBoolean("sync_appSettings", true).get(),
            extensionStores = preferenceStore.getBoolean("sync_extensionStores", true).get(),
            sourceSettings = preferenceStore.getBoolean("sync_sourceSettings", true).get(),
            privateSettings = preferenceStore.getBoolean("sync_privateSettings", true).get(),

            // SY -->
            customInfo = preferenceStore.getBoolean("sync_customInfo", true).get(),
            readEntries = preferenceStore.getBoolean("sync_readEntries", true).get(),
            savedSearchesFeeds = preferenceStore.getBoolean("sync_savedSearchesFeeds", true).get(),
            // SY <--
        )
    }

    fun setSyncSettings(syncSettings: SyncSettings) {
        preferenceStore.getBoolean("sync_library_entries", true).set(syncSettings.libraryEntries)
        preferenceStore.getBoolean("sync_categories", true).set(syncSettings.categories)
        preferenceStore.getBoolean("sync_chapters", true).set(syncSettings.chapters)
        preferenceStore.getBoolean("sync_tracking", true).set(syncSettings.tracking)
        preferenceStore.getBoolean("sync_history", true).set(syncSettings.history)
        preferenceStore.getBoolean("sync_appSettings", true).set(syncSettings.appSettings)
        preferenceStore.getBoolean("sync_extensionStores", true).set(syncSettings.extensionStores)
        preferenceStore.getBoolean("sync_sourceSettings", true).set(syncSettings.sourceSettings)
        preferenceStore.getBoolean("sync_privateSettings", true).set(syncSettings.privateSettings)

        // SY -->
        preferenceStore.getBoolean("sync_customInfo", true).set(syncSettings.customInfo)
        preferenceStore.getBoolean("sync_readEntries", true).set(syncSettings.readEntries)
        preferenceStore.getBoolean("sync_savedSearchesFeeds", true).set(syncSettings.savedSearchesFeeds)
        // SY <--
    }

    fun getSyncTriggerOptions(): SyncTriggerOptions {
        // Once, for those who use Telegram: the phone looks at the latest file when the app opens or resumes and after a chapter is read, so no tap is needed
        val migrated = preferenceStore.getBoolean(Preference.appStateKey("sync_triggers_telegram_v1"), false)
        if (!migrated.get() && syncService.get().let { it == SyncManager.SyncService.TELEGRAM.value || it == SyncManager.SyncService.DRIVE.value }) {
            preferenceStore.getBoolean("sync_on_chapter_read", true).set(true)
            preferenceStore.getBoolean("sync_on_app_start", true).set(true)
            preferenceStore.getBoolean("sync_on_app_resume", true).set(true)
            migrated.set(true)
        }
        return SyncTriggerOptions(
            syncOnChapterRead = preferenceStore.getBoolean("sync_on_chapter_read", true).get(),
            syncOnChapterOpen = preferenceStore.getBoolean("sync_on_chapter_open", false).get(),
            syncOnAppStart = preferenceStore.getBoolean("sync_on_app_start", true).get(),
            syncOnAppResume = preferenceStore.getBoolean("sync_on_app_resume", true).get(),
        )
    }

    fun setSyncTriggerOptions(syncTriggerOptions: SyncTriggerOptions) {
        preferenceStore.getBoolean("sync_on_chapter_read", true)
            .set(syncTriggerOptions.syncOnChapterRead)
        preferenceStore.getBoolean("sync_on_chapter_open", false)
            .set(syncTriggerOptions.syncOnChapterOpen)
        preferenceStore.getBoolean("sync_on_app_start", true)
            .set(syncTriggerOptions.syncOnAppStart)
        preferenceStore.getBoolean("sync_on_app_resume", true)
            .set(syncTriggerOptions.syncOnAppResume)
    }

    // KMK -->
    val showSyncingProgressBanner: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("pref_show_syncing_progress_banner_key"),
        true,
    )
    // KMK <--
}
