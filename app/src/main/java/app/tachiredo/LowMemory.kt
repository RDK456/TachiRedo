package app.tachiredo

import android.app.ActivityManager
import android.app.Application
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Smaller image cache, fewer downloads of pictures at once and a still Home. On by itself on small phones. */
object LowMemory {

    /** Phones sold as 3 GB report a little under it, 4 GB ones well over. */
    private const val SMALL = 3_500_000_000L

    fun preference(): Preference<Boolean> {
        val manager = Injekt.get<Application>().getSystemService(ActivityManager::class.java)
        val small = manager != null &&
            (manager.isLowRamDevice || ActivityManager.MemoryInfo().also(manager::getMemoryInfo).totalMem < SMALL)
        return Injekt.get<PreferenceStore>().getBoolean("tachiredo_low_memory", small)
    }

    val on get() = preference().get()
}
