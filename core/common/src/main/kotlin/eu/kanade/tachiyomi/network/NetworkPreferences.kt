package eu.kanade.tachiyomi.network

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

class NetworkPreferences(
    preferenceStore: PreferenceStore,
) {

    /* KMK --> fun verboseLogging(): Preference<Boolean> {
        return preferenceStore.getBoolean("verbose_logging", verboseLogging)
    } KMK <-- */

    /** For sites with broken certificates. Signing in to services never goes without the check. */
    val ignoreSsl: Preference<Boolean> = preferenceStore.getBoolean("tachiredo_ignore_ssl", false)

    val dohProvider: Preference<Int> = preferenceStore.getInt("doh_provider", -1)

    // KMK --> proxy: 0 off, 1 HTTP, 2 SOCKS
    val proxyType: Preference<Int> = preferenceStore.getInt("proxy_type", 0)
    val proxyHost: Preference<String> = preferenceStore.getString("proxy_host", "")
    val proxyPort: Preference<String> = preferenceStore.getString("proxy_port", "")
    val proxyUser: Preference<String> = preferenceStore.getString(Preference.privateKey("proxy_user"), "")
    val proxyPassword: Preference<String> = preferenceStore.getString(Preference.privateKey("proxy_password"), "")
    // KMK <--

    val defaultUserAgent: Preference<String> = preferenceStore.getString(
        "default_user_agent",
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36",
    )
}
