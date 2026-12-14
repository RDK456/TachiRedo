package app.tachiredo.reader

import android.content.Context
import android.speech.tts.TextToSpeech
import app.tachiredo.source.NovelPages
import eu.kanade.tachiyomi.source.model.Page
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale

/**
 * Speaks a novel page, with a downloaded neural voice if one is installed and chosen, else with the phone's own
 * voice. Asking again stops it.
 */
class ReadAloud(private val context: Context) {

    private var speech: TextToSpeech? = null
    private var neural: SupertonicSpeechEngine? = null

    fun toggle(page: Page) {
        val engine = neural
        if (engine?.hasActiveRun() == true) {
            engine.stopPlayback()
            return
        }
        if (speech?.isSpeaking == true) {
            speech?.stop()
            return
        }
        val sid = SupertonicVoices.parseSpeakerId(voice().get())
        if (sid != null && SupertonicModelManager.isInstalled(context)) {
            speakNeural(page, sid)
        } else {
            speakSystem(page)
        }
    }

    private fun speakNeural(page: Page, sid: Int) {
        val engine = neural ?: SupertonicSpeechEngine(context).also { neural = it }
        val paragraphs = page.url.split('\n').filter { it.isNotBlank() }
        engine.startQueue(
            items = paragraphs.mapIndexed { index, text -> EnrichedUtterance(index, text, sid) },
            startIndex = 0,
            baseSpeed = 1f,
            languageTag = Locale.getDefault().toLanguageTag(),
            listener = object : SupertonicSpeechEngine.Listener {
                override fun onUtteranceStarted(queueIndex: Int) = Unit
                override fun onQueueFinished() = Unit
                override fun onEngineError(error: Throwable) {
                    android.util.Log.w("ReadAloud", error)
                }
            },
        )
    }

    private fun speakSystem(page: Page) {
        val current = speech
        if (current != null) {
            current.speak(page)
        } else {
            speech = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) speech?.speak(page)
            }
        }
    }

    private fun TextToSpeech.speak(page: Page) {
        page.url.chunked(TextToSpeech.getMaxSpeechInputLength()).forEachIndexed { index, part ->
            speak(part, if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "page$index")
        }
    }

    fun shutdown() {
        speech?.shutdown()
        speech = null
        neural?.release(releaseModel = true)
        neural = null
    }

    companion object {
        fun canRead(page: Page) = page.imageUrl?.startsWith(NovelPages.HOST) == true

        /** The chosen neural voice; empty for the phone's own. */
        fun voice() = Injekt.get<PreferenceStore>().getString("tachiredo_voice", "")
    }
}
