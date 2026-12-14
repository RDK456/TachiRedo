package app.tachiredo.display

import android.app.Activity
import android.os.Build
import android.os.PowerManager
import androidx.core.content.getSystemService
import eu.kanade.domain.ui.UiPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Some phones keep an app at 60 Hz unless it asks for more. Asked for only while wanted and not saving battery;
 * phones that can lower the rate for a still page go on doing so.
 */
fun Activity.applyRefreshRate() {
    val wanted = Injekt.get<UiPreferences>().highRefreshRate.get() &&
        getSystemService<PowerManager>()?.isPowerSaveMode != true

    @Suppress("DEPRECATION")
    val display = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay)
        ?: return
    val current = display.mode
    // The fastest mode at the resolution already in use
    val fastest = display.supportedModes
        .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
        .maxByOrNull { it.refreshRate }
    val mode = if (wanted) fastest?.modeId ?: 0 else 0
    if (window.attributes.preferredDisplayModeId != mode) {
        window.attributes = window.attributes.apply { preferredDisplayModeId = mode }
    }
}
