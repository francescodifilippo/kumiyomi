package kumiyomi.readerplugin.host

import kumiyomi.readerplugin.api.ApiVersion
import kumiyomi.readerplugin.api.Capability
import kumiyomi.readerplugin.api.ReaderPluginManifest

/**
 * What a plugin declares about itself in its manifest.
 *
 * @property unknownCapabilities Declared capability names this API version doesn't know, which a plugin built for a
 * newer API may use.
 */
data class ReaderPluginDescriptor(
    val id: String,
    val name: String,
    val entryClass: String,
    val minApi: ApiVersion,
    val maxApi: ApiVersion,
    val capabilities: Set<Capability>,
    val unknownCapabilities: Set<String>,
) {

    companion object {
        /** Reads the descriptor of [pkg], or returns null when an entry is missing or invalid. */
        fun of(pkg: ReaderPluginPackage): ReaderPluginDescriptor? {
            val metadata = pkg.metadata
            val id = metadata[ReaderPluginManifest.METADATA_ID]?.takeIf { it.isNotBlank() } ?: return null
            val entryClass = metadata[ReaderPluginManifest.METADATA_CLASS]?.takeIf { it.isNotBlank() } ?: return null
            val apiRange = metadata[ReaderPluginManifest.METADATA_API_RANGE]?.split('-') ?: return null
            if (apiRange.size != 2) return null
            val minApi = ApiVersion.parse(apiRange[0]) ?: return null
            val maxApi = ApiVersion.parse(apiRange[1]) ?: return null
            if (minApi > maxApi) return null
            val (known, unknown) = metadata[ReaderPluginManifest.METADATA_CAPABILITIES].orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .partition { name -> Capability.entries.any { it.name == name } }
            return ReaderPluginDescriptor(
                id = id,
                name = metadata[ReaderPluginManifest.METADATA_NAME]?.takeIf { it.isNotBlank() } ?: pkg.label,
                entryClass = if (entryClass.startsWith(".")) pkg.packageName + entryClass else entryClass,
                minApi = minApi,
                maxApi = maxApi,
                capabilities = known.mapTo(mutableSetOf(), Capability::valueOf),
                unknownCapabilities = unknown.toSet(),
            )
        }
    }
}
