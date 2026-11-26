package kumiyomi.readerplugin.api

/**
 * The manifest entries that describe a reader plugin. The app reads them without loading any plugin code.
 *
 * A plugin declares `<uses-feature android:name="kumiyomi.reader.plugin" android:required="true" />` and these
 * `<meta-data>` entries on its `<application>`. Every value must be a string: the app ignores a value that aapt
 * stores as a number, such as `1.0`.
 */
object ReaderPluginManifest {
    const val FEATURE = "kumiyomi.reader.plugin"

    /** The stable plugin id, such as `com.example.myplugin`. */
    const val METADATA_ID = "kumiyomi.reader.plugin.id"

    /** The name shown to users. */
    const val METADATA_NAME = "kumiyomi.reader.plugin.name"

    /**
     * The fully qualified [ReaderPlugin] class. Relative names are rejected: the build doesn't expand meta-data values,
     * and the package name is the application ID, which can differ from the namespace holding the class.
     */
    const val METADATA_CLASS = "kumiyomi.reader.plugin.class"

    /** The oldest and newest [ApiVersion] the plugin works with, both inclusive, as `1.0-1.2`. */
    const val METADATA_API_RANGE = "kumiyomi.reader.plugin.apiRange"

    /** The [Capability] names the plugin uses, separated by commas. May be empty. */
    const val METADATA_CAPABILITIES = "kumiyomi.reader.plugin.capabilities"
}
