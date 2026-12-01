package kumiyomi.readerplugin.host

import kumiyomi.readerplugin.api.Point
import kumiyomi.readerplugin.api.Region
import kotlin.math.abs
import kotlin.math.hypot

/** The regions that plugins describe for one page. */
class PageOverlay(val regions: List<Region>) {

    /** Where the marker of [region] goes in the view. */
    fun marker(region: Region, transform: PageTransform): Point {
        val bounds = transform.bounds(region)
        return Point(bounds.right, bounds.top)
    }

    /**
     * The region a tap at ([x], [y]) in the view opens: of the regions under the tap or with a marker within
     * [markerTouchRadius] of it, the smallest.
     */
    fun regionAt(transform: PageTransform, markerTouchRadius: Float, x: Float, y: Float): Region? {
        val point = transform.toSource(x, y)
        return regions
            .filter { region ->
                val marker = marker(region, transform)
                region.polygon.encloses(point) || hypot(marker.x - x, marker.y - y) <= markerTouchRadius
            }
            .minByOrNull { it.polygon.area() }
    }
}

/** Whether [point] is inside the polygon, by the even-odd rule. */
private fun List<Point>.encloses(point: Point): Boolean {
    var inside = false
    for (i in indices) {
        val a = this[i]
        val b = this[(i + 1) % size]
        if ((a.y > point.y) != (b.y > point.y) &&
            point.x < (b.x - a.x) * (point.y - a.y) / (b.y - a.y) + a.x
        ) {
            inside = !inside
        }
    }
    return inside
}

/** The shoelace area. */
private fun List<Point>.area(): Float = abs(
    indices.sumOf { i ->
        val a = this[i]
        val b = this[(i + 1) % size]
        (a.x * b.y - b.x * a.y).toDouble()
    }.toFloat(),
) / 2
