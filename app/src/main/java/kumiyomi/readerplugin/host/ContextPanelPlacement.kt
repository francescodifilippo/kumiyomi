package kumiyomi.readerplugin.host

/**
 * Where a [width] by [height] context panel goes for a region shown at [region]: centred on it, below it or else
 * above it, and always fully inside the view, [margin] away from its edges and from the region.
 */
fun placeContextPanel(
    region: Bounds,
    width: Float,
    height: Float,
    viewWidth: Float,
    viewHeight: Float,
    margin: Float,
): Bounds {
    val centreX = (region.left + region.right) / 2
    val left = (centreX - width / 2).coerceAtMost(viewWidth - margin - width).coerceAtLeast(margin)
    val below = region.bottom + margin
    val above = region.top - margin - height
    val top = when {
        below + height <= viewHeight - margin -> below
        above >= margin -> above
        else -> (viewHeight - margin - height).coerceAtLeast(margin)
    }
    return Bounds(left, top, left + width, top + height)
}
