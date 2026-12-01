package kumiyomi.readerplugin.reader

import android.view.ViewGroup.LayoutParams
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderPageImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kumiyomi.readerplugin.api.PageContext
import kumiyomi.readerplugin.api.PageIdentity
import kumiyomi.readerplugin.host.ReaderPluginSession

/** Shows the regions that the plugins of [session] describe for the page a pager [view] shows. */
class PagerPageRegions(
    private val view: ReaderPageImageView,
    private val session: ReaderPluginSession,
    private val scope: CoroutineScope,
) {

    /** The page as told to the plugins, once it was. */
    private var shownPage: PageIdentity? = null

    private var job: Job? = null

    private var overlay: RegionOverlayView? = null

    /** The view shows the source image of [page] as it is: not split, rotated, cropped or animated. */
    fun sourceImageShown(page: ReaderPage) {
        if (shownPage != null) return
        val (width, height) = view.imageSize() ?: return
        val identity = page.identity.let { PageIdentity(it.chapterId, it.position, it.resourceName) }
        shownPage = identity
        val pageOverlay = session.pageReady(PageContext(identity, width, height))
        job = scope.launch {
            val regions = pageOverlay.await()
            if (regions.regions.isEmpty()) return@launch
            overlay = RegionOverlayView(view.context, regions, view::pagerTransform).also {
                view.addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            }
        }
    }

    /** Lets a region take a tap at ([x], [y]) in the view. Returns false when the tap is left to the reader. */
    fun onTap(x: Float, y: Float): Boolean = overlay?.onTap(x, y) == true

    fun closeContextPanel() {
        overlay?.closePanel()
    }

    /** The view is gone. */
    fun dispose() {
        job?.cancel()
        shownPage?.let(session::pageDisposed)
        shownPage = null
    }
}
