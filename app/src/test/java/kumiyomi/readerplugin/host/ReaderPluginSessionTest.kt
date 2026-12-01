package kumiyomi.readerplugin.host

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kumiyomi.readerplugin.api.PageContext
import kumiyomi.readerplugin.api.PageContribution
import kumiyomi.readerplugin.api.PageIdentity
import kumiyomi.readerplugin.api.Point
import kumiyomi.readerplugin.api.ReaderPlugin
import kumiyomi.readerplugin.api.Region
import org.junit.jupiter.api.Test

class ReaderPluginSessionTest {

    private val firstPage = PageIdentity(chapterId = 1, position = 0, resourceName = "001.jpg")

    private val dialogue = Region(
        polygon = listOf(Point(10f, 10f), Point(110f, 10f), Point(110f, 60f), Point(10f, 60f)),
        label = "Dialogue",
        text = "Hello",
    )

    private class FakePlugin(private val regions: (PageContext) -> List<Region> = { emptyList() }) : ReaderPlugin {
        val events = mutableListOf<String>()

        override fun onSessionOpened() {
            events += "opened"
        }

        override fun onPageReady(page: PageContext): PageContribution {
            events += "ready ${page.identity.position}"
            return PageContribution(regions(page))
        }

        override fun onPageDisposed(page: PageIdentity) {
            events += "disposed ${page.position}"
        }

        override fun onSessionClosed() {
            events += "closed"
        }
    }

    private fun TestScope.session(vararg plugins: ReaderPlugin) =
        ReaderPluginSession(StandardTestDispatcher(testScheduler)) { plugins.toList() }

    private val page = PageContext(firstPage, width = 800, height = 1200)

    @Test
    fun `a ready page gets the regions the plugin describes for it`() = runTest {
        val plugin = FakePlugin { page -> if (page.identity == firstPage) listOf(dialogue) else emptyList() }
        val session = session(plugin)

        val overlay = session.pageReady(page).await()

        overlay.regions shouldBe listOf(dialogue)
    }

    @Test
    fun `plugins see the session and its pages in lifecycle order`() = runTest {
        val plugin = FakePlugin()
        val session = session(plugin)

        session.pageReady(page)
        session.pageDisposed(firstPage)
        session.close()
        advanceUntilIdle()

        plugin.events shouldBe listOf("opened", "ready 0", "disposed 0", "closed")
    }

    @Test
    fun `a page the reader shows twice at once is ready and disposed once`() = runTest {
        val plugin = FakePlugin { listOf(dialogue) }
        val session = session(plugin)

        session.pageReady(page).await()
        val second = session.pageReady(page).await()
        session.pageDisposed(firstPage)
        advanceUntilIdle()

        second.regions shouldBe listOf(dialogue)
        plugin.events shouldBe listOf("opened", "ready 0")

        session.pageDisposed(firstPage)
        advanceUntilIdle()

        plugin.events shouldBe listOf("opened", "ready 0", "disposed 0")
    }

    @Test
    fun `a plugin that throws adds nothing and leaves the other plugins' regions`() = runTest {
        val failing = object : ReaderPlugin {
            override fun onSessionOpened() = error("broken")
            override fun onPageReady(page: PageContext): PageContribution = error("broken")
        }
        val session = session(failing, FakePlugin { listOf(dialogue) })

        val overlay = session.pageReady(page).await()

        overlay.regions shouldBe listOf(dialogue)
    }

    @Test
    fun `a page disposed and shown again is ready again`() = runTest {
        val plugin = FakePlugin()
        val session = session(plugin)

        session.pageReady(page)
        session.pageDisposed(firstPage)
        session.pageReady(page)
        advanceUntilIdle()

        plugin.events shouldBe listOf("opened", "ready 0", "disposed 0", "ready 0")
    }

    @Test
    fun `closing the session disposes the pages still shown`() = runTest {
        val plugin = FakePlugin()
        val session = session(plugin)

        session.pageReady(page)
        session.close()
        advanceUntilIdle()

        plugin.events shouldBe listOf("opened", "ready 0", "disposed 0", "closed")
    }

    @Test
    fun `a session opened while the previous one is closing opens after it closed`() = runTest {
        val plugin = FakePlugin()
        val lane = StandardTestDispatcher(testScheduler)
        val previous = ReaderPluginSession(lane) { listOf(plugin) }
        previous.pageReady(page)
        advanceUntilIdle()

        // The reader builds the next viewer before it destroys the previous one
        val next = ReaderPluginSession(lane) { listOf(plugin) }
        previous.close()
        next.pageReady(page)
        advanceUntilIdle()

        plugin.events shouldBe listOf("opened", "ready 0", "disposed 0", "closed", "opened", "ready 0")
    }
}
