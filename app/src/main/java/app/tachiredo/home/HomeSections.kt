package app.tachiredo.home

import dev.icerock.moko.resources.StringResource
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

enum class HomeSection(val title: StringResource) {
    CONTINUE(KMR.strings.tachiredo_continue),
    FOR_YOU(KMR.strings.tachiredo_for_you),
    TOP_PICKS(KMR.strings.tachiredo_top_picks),
    RISING(KMR.strings.tachiredo_rising),
    COMPLETED(KMR.strings.tachiredo_completed),
}

/** How the picks on Home are laid out, the four ways Aeon offers. */
enum class HomeLayout(val title: StringResource) {
    SHOWCASE(KMR.strings.tachiredo_layout_showcase),
    DETAIL(KMR.strings.tachiredo_layout_detail),
    GRID(KMR.strings.tachiredo_layout_grid),
    LIST(KMR.strings.tachiredo_layout_list),
    ;

    companion object {
        fun preference() = Injekt.get<PreferenceStore>().getString("tachiredo_home_layout", SHOWCASE.name)

        fun load() = entries.firstOrNull { it.name == preference().get() } ?: SHOWCASE
    }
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
