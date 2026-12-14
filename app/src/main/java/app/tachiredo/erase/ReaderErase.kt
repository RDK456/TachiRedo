package app.tachiredo.erase

import android.graphics.Color
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.i18n.kmk.KMR

/** Puts the erase gesture over a reader. The activity passes every touch here first. */
class ReaderErase(
    private val activity: AppCompatActivity,
    private val pages: () -> View,
    private val title: () -> String?,
    private val menuVisible: () -> Boolean,
    /** Tells whatever is under the finger that the touch is over. */
    private val cancelTouch: (MotionEvent) -> Unit,
) : EraseController.Host {

    private val overlay = EraseOverlayView(activity)
    private val controller = EraseController(overlay, Erasing.hider, activity.lifecycleScope, this)

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = controller.onBackPressed()
    }

    init {
        activity.addContentView(
            overlay,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        overlay.onActiveChanged = { backCallback.isEnabled = it }
        activity.onBackPressedDispatcher.addCallback(activity, backCallback)
    }

    fun onTouch(event: MotionEvent): EraseController.TouchResult = controller.onTouchEvent(event)

    override val isEraseGestureEnabled: Boolean get() = Erasing.gesture.get()

    override val mangaTitle: String? get() = title()

    override val pageBackgroundColor: Int get() = Color.BLACK

    override fun canStartEraseAt(rawX: Int, rawY: Int): Boolean = !menuVisible()

    override fun findEraseTarget(rawX: Float, rawY: Float): ErasePageTarget? {
        val rect = Rect()
        val host = pages().pageViews().firstOrNull {
            it.isShown && it.getGlobalVisibleRect(rect) && rect.contains(rawX.toInt(), rawY.toInt())
        } as? ViewGroup ?: return null
        val image = (0 until host.childCount)
            .map(host::getChildAt)
            .filterIsInstance<SubsamplingScaleImageView>()
            .firstOrNull { it.isReady } ?: return null
        return ErasePageTarget(image, host.shownImage ?: return null)
    }

    override fun cancelTouchFor(event: MotionEvent) = cancelTouch(event)

    override fun onEraseGestureRecognized() = Unit

    override fun onImageErased(ruleIds: List<Long>) {
        // Every page that is loaded may carry the same image
        pages().pageViews().toList().forEach { it.shownImage?.refresh?.invoke() }
        activity.toast(KMR.strings.tachiredo_erased)
    }

    override fun showEraseMessage(message: StringResource) {
        activity.toast(message)
    }
}
