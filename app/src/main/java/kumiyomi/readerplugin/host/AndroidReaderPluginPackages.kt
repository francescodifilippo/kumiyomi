package kumiyomi.readerplugin.host

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import kumiyomi.readerplugin.api.ReaderPluginManifest
import mihon.data.dalvik.DelegateLastClassLoaderCompat

@Inject
@ContributesBinding(AppScope::class)
class AndroidReaderPluginPackages(
    private val context: Context,
) : ReaderPluginPackages {

    override fun installed(): List<ReaderPluginPackage> {
        val pm = context.packageManager
        val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PACKAGE_FLAGS.toLong()))
        } else {
            pm.getInstalledPackages(PACKAGE_FLAGS)
        }
        return installed
            .filter { pkg -> pkg.reqFeatures.orEmpty().any { it.name == ReaderPluginManifest.FEATURE } }
            .mapNotNull { pkg ->
                val appInfo = pkg.applicationInfo ?: return@mapNotNull null
                val metaData = appInfo.metaData
                ReaderPluginPackage(
                    packageName = pkg.packageName,
                    label = pm.getApplicationLabel(appInfo).toString(),
                    versionName = pkg.versionName,
                    versionCode = PackageInfoCompat.getLongVersionCode(pkg),
                    signatures = ExtensionLoader.getSignatures(pkg).orEmpty(),
                    metadata = metaData?.keySet().orEmpty()
                        .filter { it.startsWith(METADATA_PREFIX) }
                        .mapNotNull { key -> metaData.getString(key)?.let { key to it } }
                        .toMap(),
                    apkPath = appInfo.sourceDir,
                )
            }
    }

    override fun instantiate(pkg: ReaderPluginPackage, className: String): Any {
        val classLoader = DelegateLastClassLoaderCompat(pkg.apkPath, null, context.classLoader)
        return Class.forName(className, false, classLoader).getDeclaredConstructor().newInstance()
    }

    private companion object {
        const val METADATA_PREFIX = "${ReaderPluginManifest.FEATURE}."

        @Suppress("DEPRECATION")
        val PACKAGE_FLAGS = PackageManager.GET_CONFIGURATIONS or
            PackageManager.GET_META_DATA or
            PackageManager.GET_SIGNATURES or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)
    }
}
