package app.tachiredo.extras

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Titles kept out of the library, history and updates until the PIN is given. While it is locked those screens look
 * like a library without them.
 * shortcut: hides, does not encrypt; downloads and search still know the titles, encrypt if that is ever wanted.
 */
object Vault {
    private val store: PreferenceStore get() = Injekt.get()
    val ids: Preference<Set<String>> get() = store.getStringSet(Preference.appStateKey("tachiredo_vault"), emptySet())
    val pin: Preference<String> get() = store.getString(Preference.appStateKey("tachiredo_vault_pin"), "")
    val unlocked = MutableStateFlow(false)

    fun <T> Flow<List<T>>.withoutVault(id: (T) -> Long): Flow<List<T>> =
        combine(this, ids.changes(), unlocked) { items, hidden, open ->
            if (open || hidden.isEmpty()) items else items.filter { id(it).toString() !in hidden }
        }
}
