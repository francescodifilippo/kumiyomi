package kumiyomi.readerplugin.host

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import kumiyomi.readerplugin.api.ApiVersion
import kumiyomi.readerplugin.api.Capability
import kumiyomi.readerplugin.api.ReaderPlugin
import kumiyomi.readerplugin.api.ReaderPluginManifest
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.Preference

class ReaderPluginRegistryTest {

    private class SamplePlugin : ReaderPlugin

    private class FakePackages(vararg packages: ReaderPluginPackage) : ReaderPluginPackages {
        var installed = packages.toList()
        var construct: () -> Any = { SamplePlugin() }
        val instantiated = mutableListOf<String>()

        override fun installed() = installed

        override fun instantiate(pkg: ReaderPluginPackage, className: String): Any {
            instantiated += className
            return construct()
        }
    }

    private val validMetadata = mapOf(
        ReaderPluginManifest.METADATA_ID to "com.example.plugin",
        ReaderPluginManifest.METADATA_NAME to "Example",
        ReaderPluginManifest.METADATA_CLASS to "com.example.plugin.ExamplePlugin",
        ReaderPluginManifest.METADATA_API_RANGE to "1.0-1.0",
        ReaderPluginManifest.METADATA_CAPABILITIES to "",
    )

    private fun apiRange(min: String, max: String) = ReaderPluginManifest.METADATA_API_RANGE to "$min-$max"

    private fun pluginPackage(
        packageName: String = "com.example.plugin",
        signatures: List<String> = listOf("key"),
        metadata: Map<String, String> = validMetadata,
    ) = ReaderPluginPackage(
        packageName = packageName,
        label = "Example label",
        versionName = "1.0",
        versionCode = 1,
        signatures = signatures,
        metadata = metadata,
        apkPath = "/data/app/$packageName/base.apk",
    )

    private fun registry(packages: FakePackages, store: InMemoryPreferenceStore = InMemoryPreferenceStore()) =
        ReaderPluginRegistry(packages, ReaderPluginPreferences(store), hostApi = ApiVersion(1, 0))

    @Test
    fun `an untrusted plugin is listed but never instantiated`() = runTest {
        val packages = FakePackages(pluginPackage())
        val registry = registry(packages)

        registry.refresh()

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Untrusted("key")
        packages.instantiated.shouldBeEmpty()
    }

    @Test
    fun `a trusted plugin runs only once the user enables it`() = runTest {
        val packages = FakePackages(pluginPackage())
        val registry = registry(packages)

        registry.refresh()
        registry.trust("com.example.plugin", "key")

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Disabled
        packages.instantiated.shouldBeEmpty()

        registry.setEnabled("com.example.plugin", true)

        registry.plugins.value.single().status.shouldBeInstanceOf<ReaderPluginStatus.Enabled>()
        packages.instantiated shouldBe listOf("com.example.plugin.ExamplePlugin")
    }

    @Test
    fun `a disabled plugin stops running`() = runTest {
        val packages = FakePackages(pluginPackage())
        val registry = registry(packages)
        registry.refresh()
        registry.trust("com.example.plugin", "key")
        registry.setEnabled("com.example.plugin", true)

        registry.setEnabled("com.example.plugin", false)

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Disabled
    }

    @Test
    fun `trusting a source extension never trusts a plugin`() = runTest {
        val store = InMemoryPreferenceStore(
            sequenceOf(
                InMemoryPreferenceStore.InMemoryPreference(
                    Preference.appStateKey("trusted_extensions"),
                    setOf("com.example.plugin:1:key"),
                    emptySet(),
                ),
            ),
        )
        val packages = FakePackages(pluginPackage())
        val registry = registry(packages, store)

        registry.refresh()

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Untrusted("key")
    }

    @Test
    fun `an update signed with another key is untrusted again`() = runTest {
        val packages = FakePackages(pluginPackage())
        val registry = registry(packages)
        registry.refresh()
        registry.trust("com.example.plugin", "key")
        registry.setEnabled("com.example.plugin", true)

        packages.installed = listOf(pluginPackage(signatures = listOf("other key")))
        registry.refresh()

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Untrusted("other key")
    }

    @Test
    fun `trusting a new signing key needs the plugin to be enabled again`() = runTest {
        val packages = FakePackages(pluginPackage())
        val registry = registry(packages)
        registry.refresh()
        registry.trust("com.example.plugin", "key")
        registry.setEnabled("com.example.plugin", true)
        packages.installed = listOf(pluginPackage(signatures = listOf("other key")))
        registry.refresh()

        registry.trust("com.example.plugin", "other key")

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Disabled
        packages.instantiated.size shouldBe 1
    }

    @Test
    fun `a plugin whose API range does not cover this version is incompatible and never runs`() = runTest {
        val packages = FakePackages(
            pluginPackage("com.example.old", metadata = validMetadata + apiRange("0.1", "0.9")),
            pluginPackage("com.example.new", metadata = validMetadata + apiRange("1.1", "2.0")),
            pluginPackage("com.example.current", metadata = validMetadata + apiRange("0.9", "1.0")),
        )
        val registry = registry(packages)
        registry.refresh()
        listOf("com.example.old", "com.example.new", "com.example.current").forEach {
            registry.trust(it, "key")
            registry.setEnabled(it, true)
        }

        registry.plugins.value.map { it.packageName to it.status::class } shouldBe listOf(
            "com.example.old" to ReaderPluginStatus.Incompatible::class,
            "com.example.new" to ReaderPluginStatus.Incompatible::class,
            "com.example.current" to ReaderPluginStatus.Enabled::class,
        )
        registry.plugins.value.first().status shouldBe ReaderPluginStatus.Incompatible(
            minApi = ApiVersion(0, 1),
            maxApi = ApiVersion(0, 9),
        )
        packages.instantiated.size shouldBe 1
    }

    @Test
    fun `a plugin with a missing or invalid manifest entry is malformed`() = runTest {
        val packages = FakePackages(
            pluginPackage("com.example.noclass", metadata = validMetadata - ReaderPluginManifest.METADATA_CLASS),
            pluginPackage("com.example.noid", metadata = validMetadata - ReaderPluginManifest.METADATA_ID),
            pluginPackage(
                "com.example.relativeclass",
                metadata = validMetadata + (ReaderPluginManifest.METADATA_CLASS to ".ExamplePlugin"),
            ),
            pluginPackage("com.example.badversion", metadata = validMetadata + apiRange("1", "1.0")),
            pluginPackage("com.example.reversed", metadata = validMetadata + apiRange("1.0", "0.9")),
            pluginPackage(
                "com.example.unknowncapability",
                metadata = validMetadata + (ReaderPluginManifest.METADATA_CAPABILITIES to "SPEECH,TELEPATHY"),
            ),
        )
        val registry = registry(packages)

        registry.refresh()

        registry.plugins.value.map { it.status }.distinct() shouldBe listOf(ReaderPluginStatus.Malformed)
    }

    @Test
    fun `a plugin declares its name and capabilities`() = runTest {
        val packages = FakePackages(
            pluginPackage(
                metadata = validMetadata + (ReaderPluginManifest.METADATA_CAPABILITIES to "PAGE_CONTEXT, SPEECH"),
            ),
        )
        val registry = registry(packages)

        registry.refresh()

        val plugin = registry.plugins.value.single()
        plugin.name shouldBe "Example"
        plugin.descriptor?.capabilities shouldBe setOf(Capability.PAGE_CONTEXT, Capability.SPEECH)
    }

    @Test
    fun `an unsigned plugin cannot be trusted`() = runTest {
        val packages = FakePackages(pluginPackage(signatures = emptyList()))
        val registry = registry(packages)

        registry.refresh()

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Unsigned
    }

    @Test
    fun `a plugin that fails to load is malfunctioning, not incompatible`() = runTest {
        val packages = FakePackages(pluginPackage())
        packages.construct = { throw ClassNotFoundException("com.example.plugin.ExamplePlugin") }
        val registry = registry(packages)
        registry.refresh()
        registry.trust("com.example.plugin", "key")

        registry.setEnabled("com.example.plugin", true)

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Malfunctioning(
            "ClassNotFoundException: com.example.plugin.ExamplePlugin",
        )
    }

    @Test
    fun `an entry class that is not a reader plugin is malfunctioning`() = runTest {
        val packages = FakePackages(pluginPackage())
        packages.construct = { Any() }
        val registry = registry(packages)
        registry.refresh()
        registry.trust("com.example.plugin", "key")

        registry.setEnabled("com.example.plugin", true)

        registry.plugins.value.single().status.shouldBeInstanceOf<ReaderPluginStatus.Malfunctioning>()
    }

    @Test
    fun `a running plugin keeps its instance until its package changes`() = runTest {
        val packages = FakePackages(pluginPackage())
        val registry = registry(packages)
        registry.refresh()
        registry.trust("com.example.plugin", "key")
        registry.setEnabled("com.example.plugin", true)
        val running = registry.plugins.value.single().status

        registry.refresh()
        registry.plugins.value.single().status shouldBe running

        packages.installed = listOf(pluginPackage().copy(versionCode = 2))
        registry.refresh()
        packages.instantiated.size shouldBe 2
    }

    @Test
    fun `a capability from a newer API makes an out-of-range plugin incompatible, not malformed`() = runTest {
        val packages = FakePackages(
            pluginPackage(
                metadata = validMetadata + apiRange("1.1", "1.1") +
                    (ReaderPluginManifest.METADATA_CAPABILITIES to "SPEECH,FROM_THE_FUTURE"),
            ),
        )
        val registry = registry(packages)

        registry.refresh()

        registry.plugins.value.single().status shouldBe ReaderPluginStatus.Incompatible(
            minApi = ApiVersion(1, 1),
            maxApi = ApiVersion(1, 1),
        )
    }
}
