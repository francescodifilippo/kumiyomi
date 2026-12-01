package kumiyomi.readerplugin.host

import io.kotest.matchers.shouldBe
import kumiyomi.readerplugin.api.Point
import kumiyomi.readerplugin.api.Region
import org.junit.jupiter.api.Test

class PageOverlayTest {

    private fun rectangle(left: Float, top: Float, right: Float, bottom: Float, label: String = "Dialogue") = Region(
        polygon = listOf(Point(left, top), Point(right, top), Point(right, bottom), Point(left, bottom)),
        label = label,
        text = label,
    )

    // An 800×1200 source image in a 400×600 page view
    private val fitted =
        PageTransform.pager(scale = 0.5f, centerX = 400f, centerY = 600f, viewWidth = 400, viewHeight = 600)

    // Zoomed to 2×, which is 4× the fitted scale, and panned to the bottom-right corner
    private val zoomedBottomRight =
        PageTransform.pager(scale = 2f, centerX = 700f, centerY = 1050f, viewWidth = 400, viewHeight = 600)

    @Test
    fun `a region on a fitted page maps to its place in the view`() {
        val region = rectangle(100f, 200f, 300f, 400f)

        fitted.bounds(region) shouldBe Bounds(50f, 100f, 150f, 200f)
    }

    @Test
    fun `a region follows the zoom and pan`() {
        val region = rectangle(600f, 900f, 800f, 1200f)

        zoomedBottomRight.bounds(region) shouldBe Bounds(0f, 0f, 400f, 600f)
    }

    @Test
    fun `a tap inside a region hits it at any zoom and pan`() {
        val region = rectangle(600f, 900f, 800f, 1200f)
        val overlay = PageOverlay(listOf(region))

        overlay.regionAt(fitted, markerTouchRadius = 0f, x = 350f, y = 550f) shouldBe region
        overlay.regionAt(zoomedBottomRight, markerTouchRadius = 0f, x = 10f, y = 10f) shouldBe region
    }

    @Test
    fun `a tap outside every region hits nothing`() {
        val overlay = PageOverlay(listOf(rectangle(600f, 900f, 800f, 1200f)))

        overlay.regionAt(fitted, markerTouchRadius = 0f, x = 250f, y = 550f) shouldBe null
    }

    @Test
    fun `a tap inside a region's bounding box but outside its outline hits nothing`() {
        val triangle = Region(
            polygon = listOf(Point(0f, 0f), Point(400f, 0f), Point(0f, 400f)),
            label = "Caption",
            text = "Caption",
        )

        PageOverlay(listOf(triangle)).regionAt(fitted, markerTouchRadius = 0f, x = 180f, y = 180f) shouldBe null
        PageOverlay(listOf(triangle)).regionAt(fitted, markerTouchRadius = 0f, x = 20f, y = 20f) shouldBe triangle
    }

    @Test
    fun `the smallest of overlapping regions wins the tap`() {
        val page = rectangle(0f, 0f, 800f, 1200f, label = "Page")
        val dialogue = rectangle(100f, 100f, 300f, 300f, label = "Dialogue")

        val overlay = PageOverlay(listOf(page, dialogue))

        overlay.regionAt(fitted, markerTouchRadius = 0f, x = 100f, y = 100f) shouldBe dialogue
    }

    private val diamond = Region(
        polygon = listOf(Point(200f, 0f), Point(400f, 200f), Point(200f, 400f), Point(0f, 200f)),
        label = "Dialogue",
        text = "Dialogue",
    )

    @Test
    fun `a region's marker sits on the top-right corner of its bounds`() {
        PageOverlay(listOf(diamond)).marker(diamond, fitted) shouldBe Point(200f, 0f)
    }

    @Test
    fun `a tap on a marker outside its region's outline hits the region`() {
        val overlay = PageOverlay(listOf(diamond))

        overlay.regionAt(fitted, markerTouchRadius = 24f, x = 195f, y = 5f) shouldBe diamond
        overlay.regionAt(fitted, markerTouchRadius = 24f, x = 150f, y = 40f) shouldBe null
    }
}
