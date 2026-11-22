package eu.kanade.tachiyomi.ui.reader.model

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.util.lang.Hash
import java.io.InputStream

open class ReaderPage(
    index: Int,
    url: String = "",
    imageUrl: String? = null,
    var stream: (() -> InputStream)? = null,
) : Page(index, url, imageUrl, null) {

    open lateinit var chapter: ReaderChapter

    /** Filled by the page loader with what the source provides, see [PageIdentity.resourceName]. */
    var resourceName: String? = null

    open val identity: PageIdentity
        get() = PageIdentity(chapter.chapter.id, index, resourceName)

    /**
     * The SHA-256 of the source image, or null before the loader sets a stream. Reads the whole image through that
     * stream, so it fails the way loading the image does and isn't for the main thread.
     */
    open fun fingerprint(): String? = stream?.invoke()?.use(Hash::sha256)

    /** Set by a viewer before the download; filled during [Page.State.DownloadImage]. */
    @Volatile
    var downloadStream: DownloadStream? = null
}
