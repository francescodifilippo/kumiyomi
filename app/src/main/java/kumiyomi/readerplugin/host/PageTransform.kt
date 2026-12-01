package kumiyomi.readerplugin.host

import kumiyomi.readerplugin.api.Point
import kumiyomi.readerplugin.api.Region

/** Maps source-image pixels to page view pixels: a view coordinate is the source one times [scale], translated. */
data class PageTransform(
    val scale: Float,
    val translateX: Float,
    val translateY: Float,
) {

    fun toView(point: Point) = Point(point.x * scale + translateX, point.y * scale + translateY)

    fun toSource(x: Float, y: Float) = Point((x - translateX) / scale, (y - translateY) / scale)

    /** The bounding box of [region] in the view. */
    fun bounds(region: Region): Bounds {
        val points = region.polygon.map(::toView)
        return Bounds(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })
    }

    companion object {
        /**
         * The transform of an unsplit, uncropped pager page shown at [scale], with the source point
         * ([centerX], [centerY]) at the centre of a [viewWidth] by [viewHeight] view.
         */
        fun pager(scale: Float, centerX: Float, centerY: Float, viewWidth: Int, viewHeight: Int) = PageTransform(
            scale = scale,
            translateX = viewWidth / 2f - centerX * scale,
            translateY = viewHeight / 2f - centerY * scale,
        )
    }
}

/** A rectangle in view pixels. */
data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)
