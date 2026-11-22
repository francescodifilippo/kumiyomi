package kumiyomi.readerplugin.host

import kumiyomi.readerplugin.api.ApiVersion
import kumiyomi.readerplugin.api.ReaderPlugin

data class InstalledReaderPlugin(
    val packageName: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    val signingKey: String?,
    val descriptor: ReaderPluginDescriptor?,
    val status: ReaderPluginStatus,
)

sealed interface ReaderPluginStatus {

    /** The manifest misses an entry, has an invalid one or declares a capability this API version lacks. */
    data object Malformed : ReaderPluginStatus

    /** The plugin's API range doesn't cover this app version. Updating the app or the plugin helps. */
    data class Incompatible(val minApi: ApiVersion, val maxApi: ApiVersion) : ReaderPluginStatus

    data object Unsigned : ReaderPluginStatus

    /** The user hasn't trusted [signingKey], the key the plugin is currently signed with. */
    data class Untrusted(val signingKey: String) : ReaderPluginStatus

    data object Disabled : ReaderPluginStatus

    data class Enabled(val plugin: ReaderPlugin) : ReaderPluginStatus

    /** The plugin is compatible and enabled but failed to load. It needs a fix in the plugin. */
    data class Malfunctioning(val message: String) : ReaderPluginStatus
}
