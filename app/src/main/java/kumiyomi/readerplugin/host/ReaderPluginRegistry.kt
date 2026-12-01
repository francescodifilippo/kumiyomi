package kumiyomi.readerplugin.host

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kumiyomi.readerplugin.api.ApiVersion
import kumiyomi.readerplugin.api.ReaderPlugin
import logcat.LogPriority
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.core.common.util.system.logcat

/**
 * Discovers installed reader plugins, decides which may run and runs them. Kept apart from the source extension
 * loader and its trust list (ADR 0004).
 */
@Inject
@SingleIn(AppScope::class)
class ReaderPluginRegistry(
    private val packages: ReaderPluginPackages,
    private val preferences: ReaderPluginPreferences,
    val hostApi: ApiVersion = ApiVersion.CURRENT,
) {

    private val _plugins = MutableStateFlow<List<InstalledReaderPlugin>>(emptyList())
    val plugins: StateFlow<List<InstalledReaderPlugin>> = _plugins.asStateFlow()

    private val lock = Any()

    fun refresh() = synchronized(lock) {
        val trusted = preferences.trustedPlugins.get()
        val enabled = preferences.enabledPlugins.get()
        val running = _plugins.value.associateBy { it.packageName }
        _plugins.value = packages.installed().map { pkg ->
            val signingKey = pkg.signatures.lastOrNull()
            val descriptor = ReaderPluginDescriptor.of(pkg)
            val status = when {
                descriptor == null -> ReaderPluginStatus.Malformed
                hostApi !in descriptor.minApi..descriptor.maxApi ->
                    ReaderPluginStatus.Incompatible(descriptor.minApi, descriptor.maxApi)
                descriptor.unknownCapabilities.isNotEmpty() -> ReaderPluginStatus.Malformed
                signingKey == null -> ReaderPluginStatus.Unsigned
                trustEntry(pkg.packageName, signingKey) !in trusted -> ReaderPluginStatus.Untrusted(signingKey)
                pkg.packageName !in enabled -> ReaderPluginStatus.Disabled
                else -> running[pkg.packageName]
                    ?.takeIf { it.versionCode == pkg.versionCode && it.signingKey == signingKey }
                    ?.status as? ReaderPluginStatus.Enabled
                    ?: load(pkg, descriptor)
            }
            InstalledReaderPlugin(
                packageName = pkg.packageName,
                name = descriptor?.name ?: pkg.label,
                versionName = pkg.versionName.orEmpty(),
                versionCode = pkg.versionCode,
                signingKey = signingKey,
                descriptor = descriptor,
                status = status,
            )
        }
    }

    /**
     * Trusts [signingKey], the key the user was shown, for [packageName]. It stays trusted across updates signed with
     * the same key and replaces any key trusted before for that package. A plugin trusted under a new key starts
     * disabled, so that the user enables what the new key signs.
     */
    fun trust(packageName: String, signingKey: String) {
        val entry = trustEntry(packageName, signingKey)
        val previous = preferences.trustedPlugins.get().filter { it.startsWith("$packageName:") }
        if (previous.any { it != entry }) preferences.enabledPlugins.getAndSet { it - packageName }
        preferences.trustedPlugins.getAndSet { it - previous.toSet() + entry }
        refresh()
    }

    private val pluginLane = Dispatchers.IO.limitedParallelism(1)

    /** Starts a session with the plugins enabled after a rescan, since the user installs plugins outside the app. */
    fun openSession() = ReaderPluginSession(pluginLane) {
        refresh()
        plugins.value.mapNotNull { (it.status as? ReaderPluginStatus.Enabled)?.plugin }
    }

    fun setEnabled(packageName: String, enabled: Boolean) {
        preferences.enabledPlugins.getAndSet { if (enabled) it + packageName else it - packageName }
        refresh()
    }

    private fun trustEntry(packageName: String, signingKey: String) = "$packageName:$signingKey"

    private fun load(pkg: ReaderPluginPackage, descriptor: ReaderPluginDescriptor): ReaderPluginStatus {
        // Plugin code can fail in any way, including linkage errors; keep that to the plugin
        val instance = try {
            packages.instantiate(pkg, descriptor.entryClass)
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e) { "Reader plugin load error: ${pkg.packageName}" }
            return ReaderPluginStatus.Malfunctioning(e.rootMessage)
        }
        if (instance !is ReaderPlugin) {
            return ReaderPluginStatus.Malfunctioning(
                "${descriptor.entryClass} isn't a ${ReaderPlugin::class.simpleName}",
            )
        }
        return ReaderPluginStatus.Enabled(instance)
    }
}

private val Throwable.rootMessage: String
    get() {
        val root = generateSequence(this) { it.cause }.last()
        return listOfNotNull(root::class.simpleName, root.message).joinToString(": ")
    }
