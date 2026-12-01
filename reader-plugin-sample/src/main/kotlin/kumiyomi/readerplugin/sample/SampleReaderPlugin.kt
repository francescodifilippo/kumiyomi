package kumiyomi.readerplugin.sample

import kumiyomi.readerplugin.api.PageContext
import kumiyomi.readerplugin.api.PageContribution
import kumiyomi.readerplugin.api.Point
import kumiyomi.readerplugin.api.ReaderPlugin
import kumiyomi.readerplugin.api.Region

/** A minimal reader plugin that shows how a plugin APK is put together: it marks one region on each first page. */
class SampleReaderPlugin : ReaderPlugin {

    override fun onPageReady(page: PageContext): PageContribution {
        if (page.identity.position != 0) return PageContribution()
        val left = page.width * 0.25f
        val right = page.width * 0.75f
        val top = page.height * 0.4f
        val bottom = page.height * 0.6f
        val region = Region(
            polygon = listOf(Point(left, top), Point(right, top), Point(right, bottom), Point(left, bottom)),
            label = "Sample region",
            text = "This region comes from the sample reader plugin. It covers the middle of the chapter's first page.",
        )
        return PageContribution(regions = listOf(region))
    }
}
