package kumiyomi.readerplugin.host

/**
 * An installed package that declares the reader plugin feature, as read from its manifest without loading its code.
 *
 * @property signatures SHA-256 digests of the signing certificates, the current one last.
 * @property metadata The package's string `<meta-data>` entries.
 * @property apkPath The apk these details were read from, so that the code that runs is the code that was checked.
 */
data class ReaderPluginPackage(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val signatures: List<String>,
    val metadata: Map<String, String>,
    val apkPath: String,
)

/** Finds installed reader plugin packages and runs their code. */
interface ReaderPluginPackages {

    fun installed(): List<ReaderPluginPackage>

    /** Loads [className] from [pkg] and calls its no-argument constructor. */
    fun instantiate(pkg: ReaderPluginPackage, className: String): Any
}
