package kumiyomi.readerplugin.host

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kumiyomi.readerplugin.api.PageContext
import kumiyomi.readerplugin.api.PageIdentity
import kumiyomi.readerplugin.api.ReaderPlugin
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/**
 * Runs the enabled plugins' lifecycle for one reader. The session opens with its first page, because the reader
 * builds its next viewer before it closes the previous one.
 *
 * @param lane Runs every plugin call, one at a time and in the order of the events, off the main thread. Sessions
 * share it, so that plugins see one session close before the next opens.
 * @param loadPlugins Finds the plugins to run, called when the session opens.
 */
class ReaderPluginSession(
    lane: CoroutineDispatcher,
    private val loadPlugins: () -> List<ReaderPlugin>,
) {

    private val scope = CoroutineScope(SupervisorJob() + lane)

    private var plugins: List<ReaderPlugin>? = null

    private fun openedPlugins(): List<ReaderPlugin> = plugins ?: loadPlugins().also { loaded ->
        plugins = loaded
        loaded.forEach { it.call { onSessionOpened() } }
    }

    /** Pages shown now, with how many views show them: the pager can hold a page twice while it rebuilds its views. */
    private val shownPages = mutableMapOf<PageIdentity, ShownPage>()

    /**
     * Tells the plugins that [page] is shown and collects what they add to it. Each call needs a [pageDisposed] call
     * once the view that showed the page is gone.
     */
    fun pageReady(page: PageContext): Deferred<PageOverlay> = scope.async {
        val shown = shownPages[page.identity]
            ?: ShownPage(PageOverlay(openedPlugins().flatMap { it.call { onPageReady(page).regions }.orEmpty() }))
        shown.views++
        shownPages[page.identity] = shown
        shown.overlay
    }

    /** Tells the plugins that [page] is no longer shown. */
    fun pageDisposed(page: PageIdentity) {
        scope.launch {
            val shown = shownPages[page] ?: return@launch
            if (--shown.views > 0) return@launch
            shownPages -= page
            openedPlugins().forEach { it.call { onPageDisposed(page) } }
        }
    }

    /** Disposes the pages still shown and closes the session, if it opened. */
    fun close() {
        scope.launch {
            plugins?.forEach { plugin ->
                shownPages.keys.forEach { page -> plugin.call { onPageDisposed(page) } }
                plugin.call { onSessionClosed() }
            }
            scope.cancel()
        }
    }

    private fun <T> ReaderPlugin.call(block: ReaderPlugin.() -> T): T? {
        // Plugin code can fail in any way, including linkage errors; keep that to the plugin
        return try {
            block()
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e) { "Reader plugin error: ${this::class.qualifiedName}" }
            null
        }
    }

    private class ShownPage(val overlay: PageOverlay, var views: Int = 0)
}
