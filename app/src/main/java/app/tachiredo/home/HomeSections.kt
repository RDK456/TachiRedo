package app.tachiredo.home

import dev.icerock.moko.resources.StringResource
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

enum class HomeSection(val title: StringResource) {
    CONTINUE(KMR.strings.tachiredo_continue),
    TOP_PICKS(KMR.strings.tachiredo_top_picks),
    RISING(KMR.strings.tachiredo_rising),
    COMPLETED(KMR.strings.tachiredo_completed),
}

/** The user's order of Home sections and which are shown, kept as "NAME,-NAME": a minus is a hidden one. */
object HomeSections {

    private fun preference() = Injekt.get<PreferenceStore>().getString("tachiredo_home_sections", "")

    fun decode(text: String): List<Pair<HomeSection, Boolean>> {
        val saved = text.split(',').mapNotNull { part ->
            HomeSection.entries.firstOrNull { it.name == part.removePrefix("-") }?.let { it to !part.startsWith("-") }
        }
        // A section added by a later version appears at the end
        return saved + HomeSection.entries.filter { entry -> saved.none { it.first == entry } }.map { it to true }
    }

    fun encode(sections: List<Pair<HomeSection, Boolean>>): String =
        sections.joinToString(",") { (section, shown) -> if (shown) section.name else "-${section.name}" }

    fun load() = decode(preference().get())

    fun save(sections: List<Pair<HomeSection, Boolean>>) = preference().set(encode(sections))
}
