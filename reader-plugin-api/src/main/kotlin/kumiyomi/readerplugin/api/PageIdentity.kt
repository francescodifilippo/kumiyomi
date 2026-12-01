package kumiyomi.readerplugin.api

/**
 * The stable identity of a source image within a chapter: its [position], plus the [resourceName] when the source
 * provides one, such as the archive entry name or the image URL. The resource name is only a hint, because sources
 * and downloads can rename files.
 */
data class PageIdentity(
    val chapterId: Long,
    val position: Int,
    val resourceName: String?,
)
