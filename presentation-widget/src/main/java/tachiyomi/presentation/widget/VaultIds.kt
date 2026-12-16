package tachiyomi.presentation.widget

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// The ids the app's private vault holds. A home screen widget never shows them.
internal fun vaultIds(): Set<String> =
    Injekt.get<PreferenceStore>().getStringSet(Preference.appStateKey("tachiredo_vault"), emptySet()).get()
