package app.tachiredo.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.runtime.collectAsState as collectFlow

/** Outlives the screen: leaving it does not stop a download of this size. */
private val downloads = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Read-aloud voices: the phone's own, or neural ones that run on the device once downloaded. */
class VoicesScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val state by SupertonicModelManager.state.collectFlow()
        val voice by ReadAloud.voice().collectAsState()
        val installed = state.let { SupertonicModelManager.isInstalled(context) }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_voices),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            LazyColumn(contentPadding = padding) {
                item { VoiceRow(stringResource(KMR.strings.tachiredo_voice_phone), voice.isEmpty()) { ReadAloud.voice().set("") } }
                item {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val current = state
                        when {
                            !SupertonicModelManager.isSupportedOnDevice() ->
                                Text(stringResource(KMR.strings.tachiredo_voice_unsupported))
                            current is SupertonicDownloadState.Downloading -> {
                                Text(stringResource(KMR.strings.tachiredo_voice_downloading))
                                LinearProgressIndicator(
                                    progress = { current.bytesRead.toFloat() / current.totalBytes.coerceAtLeast(1) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            installed -> TextButton(onClick = {
                                SupertonicModelManager.deleteModel(context)
                                ReadAloud.voice().set("")
                            }) { Text(stringResource(MR.strings.action_delete)) }
                            else -> {
                                Text(stringResource(KMR.strings.tachiredo_voice_pack))
                                if (current is SupertonicDownloadState.Failed) Text(current.message)
                                Button(
                                    onClick = {
                                        val app = context.applicationContext
                                        downloads.launch {
                                            SupertonicModelManager.downloadAndInstall(app, Injekt.get<NetworkHelper>().client)
                                        }
                                    },
                                ) { Text(stringResource(MR.strings.action_download)) }
                            }
                        }
                    }
                }
                if (installed) {
                    items(SupertonicVoices.ALL, key = { it.sid }) {
                        VoiceRow(it.displayName, voice == it.savedId) { ReadAloud.voice().set(it.savedId) }
                    }
                }
            }
        }
    }

    @Composable
    private fun VoiceRow(name: String, selected: Boolean, onSelect: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Text(name)
        }
    }
}
