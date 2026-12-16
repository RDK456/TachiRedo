package app.tachiredo.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.view.KeyEvent
import android.widget.EditText
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.withIOContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Music while reading, page turns from a gamepad, a watch or a headset, and the series glossary. */
class ReaderCompanions(
    private val activity: ReaderActivity,
    private val turn: (Int) -> Unit,
) : DefaultLifecycleObserver {
    private val store: PreferenceStore = Injekt.get()
    private val remote = store.getBoolean("tachiredo_remote_turns", false)
    private var session: MediaSession? = null
    private var track: AudioTrack? = null
    private var scene: Mood.Scene? = null
    private var music = false
    private var job: Job? = null

    override fun onResume(owner: LifecycleOwner) {
        if (!remote.get()) return
        session = MediaSession(activity, "TachiRedo reader").apply {
            setCallback(
                object : MediaSession.Callback() {
                    override fun onSkipToNext() = turn(1)
                    override fun onSkipToPrevious() = turn(-1)
                },
            )
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                    .setState(PlaybackState.STATE_PLAYING, 0, 1f)
                    .build(),
            )
            isActive = true
        }
    }

    override fun onPause(owner: LifecycleOwner) {
        session?.release()
        session = null
        stopSound()
    }

    /** Gamepad shoulder buttons and A / B. Returns true when the key was a page turn. */
    fun key(event: KeyEvent): Boolean {
        val by = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_A -> 1
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_B -> -1
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) turn(by)
        return true
    }

    fun toggleRemote() {
        remote.set(!remote.get())
        if (remote.get()) {
            onResume(activity)
            activity.toast("Next and previous track on a watch or headset now turn the page")
        } else {
            session?.release()
            session = null
            activity.toast("Watch and headset buttons no longer turn the page")
        }
    }

    fun toggleMusic(page: ReaderPage) {
        music = !music
        if (music) pageShown(page) else stopSound()
        activity.toast(if (music) "Reading music on" else "Reading music off")
    }

    fun pageShown(page: ReaderPage) {
        if (!music) return
        job?.cancel()
        job = activity.lifecycleScope.launch {
            val next = withIOContext { brightness(page)?.let(Mood::of) } ?: Mood.Scene.CALM
            if (next == scene && track != null) return@launch
            val samples = withIOContext { Mood.samples(next) }
            stopSound()
            if (!music) return@launch
            track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(Mood.RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
                .apply {
                    write(samples, 0, samples.size)
                    setLoopPoints(0, samples.size, -1)
                    play()
                }
            scene = next
        }
    }

    private fun stopSound() {
        track?.runCatching {
            stop()
            release()
        }
        track = null
        scene = null
    }

    private fun brightness(page: ReaderPage): Int? = runCatching {
        val stream = page.stream ?: return null
        val bitmap = stream().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 16 }) }
            ?: return null
        val c = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
        (Color.red(c) + Color.green(c) + Color.blue(c)) / 3
    }.getOrNull()

    fun glossary(mangaId: Long?) {
        mangaId ?: return
        val preference = store.getString("tachiredo_glossary_$mangaId", "")
        val input = EditText(activity).apply {
            setText(preference.get())
            hint = "Name or term = what it means to you"
            minLines = 6
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Glossary for this series")
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> preference.set(input.text.toString()) }
            .show()
    }
}
