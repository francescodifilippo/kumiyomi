package kumiyomi.readerplugin.api

/** What a plugin adds to a page. */
data class PageContribution(
    val regions: List<Region> = emptyList(),
)

/**
 * An area of a source image that the reader marks and opens in a context panel.
 *
 * @property polygon The outline in source-image pixels, at least three points.
 * @property label A short accessible name for the region.
 * @property text What the context panel shows.
 */
data class Region(
    val polygon: List<Point>,
    val label: String,
    val text: String,
)

/** A position in source-image pixels, from the top-left corner. */
data class Point(val x: Float, val y: Float)
