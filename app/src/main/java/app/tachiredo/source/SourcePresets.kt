package app.tachiredo.source

import eu.kanade.domain.source.service.SourcePreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** A named choice of which sources are switched on. */
@Serializable
data class SourcePreset(val name: String, val languages: Set<String>, val sources: Set<String>)

object SourcePresets {

    private fun preference() = Injekt.get<PreferenceStore>().getString("tachiredo_source_presets", "[]")

    fun all(): List<SourcePreset> =
        runCatching { Json.decodeFromString<List<SourcePreset>>(preference().get()) }.getOrDefault(emptyList())

    fun save(name: String, allIds: Set<String>) {
        val preferences = Injekt.get<SourcePreferences>()
        val preset = SourcePreset(name, preferences.enabledLanguages.get(), allIds - preferences.disabledSources.get())
        preference().set(Json.encodeToString(all().filterNot { it.name == name } + preset))
    }

    fun delete(name: String) = preference().set(Json.encodeToString(all().filterNot { it.name == name }))

    /** Sources added after the preset was saved stay off. */
    fun disabledBy(preset: SourcePreset, allIds: Set<String>): Set<String> = allIds - preset.sources

    fun apply(preset: SourcePreset, allIds: Set<String>) {
        val preferences = Injekt.get<SourcePreferences>()
        preferences.enabledLanguages.set(preset.languages)
        preferences.disabledSources.set(disabledBy(preset, allIds))
    }
}
