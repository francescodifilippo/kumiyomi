package kumiyomi.readerplugin.host

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ContextPanelPlacementTest {

    // A 200×100 panel in a 400×600 view, 10 pixels from its edges
    private fun place(region: Bounds) =
        placeContextPanel(region, width = 200f, height = 100f, viewWidth = 400f, viewHeight = 600f, margin = 10f)

    @Test
    fun `the panel opens centred below its region`() {
        place(Bounds(150f, 100f, 250f, 200f)) shouldBe Bounds(100f, 210f, 300f, 310f)
    }

    @Test
    fun `the panel opens above a region with no room below`() {
        place(Bounds(150f, 450f, 250f, 550f)) shouldBe Bounds(100f, 340f, 300f, 440f)
    }

    @Test
    fun `the panel shifts sideways to stay on screen`() {
        place(Bounds(350f, 100f, 420f, 200f)) shouldBe Bounds(190f, 210f, 390f, 310f)
        place(Bounds(-50f, 100f, 50f, 200f)) shouldBe Bounds(10f, 210f, 210f, 310f)
    }

    @Test
    fun `the panel stays on screen over a region larger than the view`() {
        place(Bounds(-100f, -100f, 500f, 700f)) shouldBe Bounds(100f, 490f, 300f, 590f)
    }
}
