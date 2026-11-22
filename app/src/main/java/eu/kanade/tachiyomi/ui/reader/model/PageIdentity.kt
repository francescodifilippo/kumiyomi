package eu.kanade.tachiyomi.ui.reader.model

/**
 * The identity of a source image within a chapter. [resourceName] is the archive entry name or the image URL when
 * the source provides one, and only a hint, because sources and downloads can rename files.
 */
data class PageIdentity(
    val chapterId: Long,
    val position: Int,
    val resourceName: String?,
)
