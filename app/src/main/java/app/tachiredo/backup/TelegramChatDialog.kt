package app.tachiredo.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

/** Connects the chat automatic backups go to, from a pasted link or from what the bot last heard. */
@Composable
fun TelegramChatDialog(preferences: BackupPreferences, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf(preferences.telegramChatId.get()) }
    var busy by remember { mutableStateOf(false) }

    // Errors name the request address, which holds the token: only ever show our own words
    fun connect(failure: StringResource, find: suspend (String) -> String?) {
        val token = preferences.telegramBotToken.get().trim()
        if (token.isEmpty()) {
            context.toast(KMR.strings.tachiredo_telegram_need_token)
            return
        }
        busy = true
        scope.launch {
            val chat = runCatching {
                withIOContext { find(token)?.also { TelegramBackup.greet(token, it) } }
            }.getOrNull()
            busy = false
            if (chat == null) {
                context.toast(failure)
            } else {
                preferences.telegramChatId.set(chat)
                context.toast(KMR.strings.tachiredo_telegram_connected)
                onDismissRequest()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KMR.strings.pref_telegram_chat)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(KMR.strings.tachiredo_telegram_steps))
                OutlinedButton(onClick = { uriHandler.openUri("https://t.me/BotFather") }) {
                    Text(stringResource(KMR.strings.tachiredo_telegram_botfather))
                }
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        connect(KMR.strings.tachiredo_telegram_not_found) { TelegramBackup.detectChat(it) }
                    },
                ) { Text(stringResource(KMR.strings.tachiredo_telegram_find)) }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(KMR.strings.tachiredo_telegram_link)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && input.isNotBlank(),
                onClick = {
                    val chat = TelegramBackup.parseChat(input)
                    if (chat == null) {
                        context.toast(KMR.strings.tachiredo_telegram_invite)
                    } else {
                        connect(KMR.strings.tachiredo_telegram_cannot_post) { chat }
                    }
                },
            ) { Text(stringResource(MR.strings.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) }
        },
    )
}
