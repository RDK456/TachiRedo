package app.tachiredo.source

import mihon.domain.extension.repository.ExtensionStoreRepository
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val DEFAULT_REPOS = listOf(
    "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb",
    "https://raw.githubusercontent.com/mojuru/cursed-manga-repo/repo/index.pb",
    "https://raw.githubusercontent.com/suwayomi/tachiyomi-extension/repo/index.pb",
    "https://raw.githubusercontent.com/yuzono/manga-repo/repo/index.json",
)

// Not an index this app can fetch: listed as it is on the user's phone
private const val MANGAYOMI = "https://kodjodevf.github.io/mangayomi-extensions/repo.json"

/** Adds each default extension repository once. One that could not be reached is tried at the next start; one the user deletes stays deleted. */
suspend fun addDefaultRepos() {
    val done = Injekt.get<PreferenceStore>().getStringSet(Preference.appStateKey("tachiredo_default_repos"), emptySet())
    val repository = Injekt.get<ExtensionStoreRepository>()
    DEFAULT_REPOS.filter { it !in done.get() }.forEach { url ->
        if (repository.insert(url).isSuccess) done.set(done.get() + url)
    }
    if (MANGAYOMI !in done.get()) {
        repository.insertFromPreference(MANGAYOMI, "kodjodevf.github.io/mangayomi-extensions")
        done.set(done.get() + MANGAYOMI)
    }
}
