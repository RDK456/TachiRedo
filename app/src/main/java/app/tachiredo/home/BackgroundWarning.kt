package app.tachiredo.home

import android.annotation.SuppressLint
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private fun dismissed() = Injekt.get<PreferenceStore>().getBoolean("tachiredo_background_warned", false)

/** True when automatic updates are on, have fallen two turns behind, and the phone may be stopping them. */
@Composable
fun updatesBlocked(): Boolean {
    val context = LocalContext.current
    val library = Injekt.get<LibraryPreferences>()
    val hours by library.autoUpdateInterval.collectAsState()
    val last by library.lastUpdatedTimestamp.collectAsState()
    val done by dismissed().collectAsState()
    if (done || hours <= 0 || last <= 0L) return false
    if (System.currentTimeMillis() - last < 2L * hours * 60 * 60 * 1000) return false
    val power = context.getSystemService(PowerManager::class.java)
    return power?.isIgnoringBatteryOptimizations(context.packageName) == false
}

@SuppressLint("BatteryLife")
@Composable
fun BackgroundWarning() {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(KMR.strings.tachiredo_updates_blocked))
            Row {
                TextButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData("package:${context.packageName}".toUri())
                        runCatching { context.startActivity(intent) }
                    },
                ) { Text(stringResource(KMR.strings.tachiredo_updates_blocked_fix)) }
                TextButton(onClick = { dismissed().set(true) }) {
                    Text(stringResource(KMR.strings.tachiredo_updates_blocked_ignore))
                }
            }
        }
    }
}
