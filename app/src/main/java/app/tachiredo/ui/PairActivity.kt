package app.tachiredo.ui

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.Toast
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.sync.SyncManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Opened by the QR code the PC app shows. Any app or page can send such a link, so nothing is set before a tap on OK. */
class PairActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent?.data?.takeIf { it.host == "pair" }?.getQueryParameter("t")
        if (token == null || !token.matches(Regex("\\d+:[\\w-]+"))) return finish()
        AlertDialog.Builder(this)
            .setTitle("Set up Telegram sync?")
            .setMessage("Your library will be synced through bot ${token.substringBefore(':')}. Only continue if this code came from TachiRedo on your own PC.")
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val preferences = Injekt.get<SyncPreferences>()
                preferences.telegramToken.set(token)
                preferences.telegramChat.set("")
                preferences.syncService.set(SyncManager.SyncService.TELEGRAM.value)
                Toast.makeText(this, "Telegram sync is set up", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { finish() }
            .show()
    }
}
