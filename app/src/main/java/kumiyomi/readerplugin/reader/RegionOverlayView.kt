package kumiyomi.readerplugin.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.isVisible
import eu.kanade.tachiyomi.util.system.dpToPx
import kumiyomi.readerplugin.api.Region
import kumiyomi.readerplugin.host.PageOverlay
import kumiyomi.readerplugin.host.PageTransform
import kumiyomi.readerplugin.host.placeContextPanel

/**
 * Draws a marker on each region of [overlay] and the context panel of the region tapped, over a page image whose
 * current mapping [transform] gives. It never takes touches, so gestures reach the page as before.
 */
@SuppressLint("ViewConstructor")
class RegionOverlayView(
    context: Context,
    private val overlay: PageOverlay,
    private val transform: () -> PageTransform?,
) : FrameLayout(context) {

    private val markerRadius = 5.dpToPx.toFloat()
    private val markerTouchRadius = 24.dpToPx.toFloat()
    private val markerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(204, 255, 255, 255) }
    private val markerOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.dpToPx.toFloat()
        color = Color.argb(153, 0, 0, 0)
    }
    private val panelMargin = 12.dpToPx.toFloat()

    private val panel = TextView(context).apply {
        isVisible = false
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        val padding = 12.dpToPx
        setPadding(padding, padding, padding, padding)
        background = GradientDrawable().apply {
            cornerRadius = 12.dpToPx.toFloat()
            setColor(Color.argb(217, 32, 33, 37))
        }
    }

    private var openRegion: Region? = null

    private var shownTransform: PageTransform? = null

    // The page image redraws itself while zooming and panning without telling its siblings, so follow it each frame
    private val followPage = ViewTreeObserver.OnPreDrawListener {
        val current = transform()
        if (current != shownTransform) {
            shownTransform = current
            invalidate()
            placePanel()
        }
        true
    }

    init {
        setWillNotDraw(false)
        addView(panel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(followPage)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(followPage)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        panel.maxWidth = minOf(w - 2 * panelMargin.toInt(), 360.dpToPx)
        panel.maxHeight = h - 2 * panelMargin.toInt()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        placePanel()
    }

    override fun onDraw(canvas: Canvas) {
        val transform = shownTransform ?: return
        overlay.regions.forEach { region ->
            val marker = overlay.marker(region, transform)
            canvas.drawCircle(marker.x, marker.y, markerRadius, markerFill)
            canvas.drawCircle(marker.x, marker.y, markerRadius, markerOutline)
        }
    }

    /**
     * Handles a tap at ([x], [y]) in this view: a tap on a region opens its context panel. A tap elsewhere closes the
     * open one and is left to the reader, so it returns false.
     */
    fun onTap(x: Float, y: Float): Boolean {
        val transform = transform() ?: return false
        val region = overlay.regionAt(transform, markerTouchRadius, x, y)
        if (region == null) {
            closePanel()
            return false
        }
        openPanel(region)
        return true
    }

    fun closePanel() {
        openRegion = null
        panel.isVisible = false
    }

    private fun openPanel(region: Region) {
        openRegion = region
        panel.text = region.text
        panel.isVisible = true
    }

    private fun placePanel() {
        val region = openRegion ?: return
        val transform = shownTransform ?: return
        val place = placeContextPanel(
            region = transform.bounds(region),
            width = panel.measuredWidth.toFloat(),
            height = panel.measuredHeight.toFloat(),
            viewWidth = width.toFloat(),
            viewHeight = height.toFloat(),
            margin = panelMargin,
        )
        panel.translationX = place.left
        panel.translationY = place.top
    }
}
