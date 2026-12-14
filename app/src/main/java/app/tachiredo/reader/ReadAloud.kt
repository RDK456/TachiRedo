package app.tachiredo.reader

import android.content.Context
import android.speech.tts.TextToSpeech
import app.tachiredo.source.NovelPages
import eu.kanade.tachiyomi.source.model.Page

/** Speaks a novel page with the phone's own text-to-speech voice. Asking again stops it. */
class ReadAloud(private val context: Context) {

    private var speech: TextToSpeech? = null

    fun toggle(page: Page) {
        val current = speech
        if (current?.isSpeaking == true) {
            current.stop()
        } else if (current != null) {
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
    }

    companion object {
        fun canRead(page: Page) = page.imageUrl?.startsWith(NovelPages.HOST) == true
    }
}
