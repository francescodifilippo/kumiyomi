package kumiyomi.readerplugin.host

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@SingleIn(AppScope::class)
class ReaderPluginPreferences(
    preferenceStore: PreferenceStore,
) {

    /** `packageName:signingKey` entries, kept apart from the source extension trust list. */
    val trustedPlugins: Preference<Set<String>> = preferenceStore.getStringSet(
        Preference.appStateKey("trusted_reader_plugins"),
        emptySet(),
    )

    /** Package names of the plugins the user enabled. */
    val enabledPlugins: Preference<Set<String>> = preferenceStore.getStringSet("enabled_reader_plugins", emptySet())
}
