package kumiyomi.readerplugin.api

/** A page the reader shows, with the size of its source image in pixels. */
data class PageContext(
    val identity: PageIdentity,
    val width: Int,
    val height: Int,
)
