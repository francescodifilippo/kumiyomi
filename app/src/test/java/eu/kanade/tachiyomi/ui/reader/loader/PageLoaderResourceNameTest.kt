package eu.kanade.tachiyomi.ui.reader.loader

import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mihon.core.archive.ArchiveEntry
import mihon.core.archive.ArchiveReader
import mihon.core.archive.EpubReader
import mihon.core.archive.archiveReader
import mihon.data.cache.ChapterCache
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class PageLoaderResourceNameTest {

    private fun archive(vararg entries: ArchiveEntry) = mockk<ArchiveReader> {
        every { useEntries<Any>(any()) } answers { firstArg<(Sequence<ArchiveEntry>) -> Any>()(entries.asSequence()) }
    }

    private fun file(name: String, isDirectory: Boolean = false) = mockk<UniFile> {
        every { this@mockk.name } returns name
        every { this@mockk.isDirectory } returns isDirectory
        every { this@mockk.isFile } returns !isDirectory
    }

    private fun folder(vararg files: UniFile) = mockk<UniFile> {
        every { isFile } returns false
        every { listFiles() } returns arrayOf(*files)
    }

    private fun downloadLoader(chapterDir: UniFile, downloadManager: DownloadManager = mockk()) = DownloadPageLoader(
        context = mockk(),
        chapter = ReaderChapter(Chapter.create()),
        manga = mockk(relaxed = true),
        source = mockk(),
        downloadManager = downloadManager,
        downloadProvider = mockk<DownloadProvider> {
            coEvery { findChapterDir(any(), any(), any(), any(), any()) } returns chapterDir
        },
    )

    private fun TestScope.httpLoader(source: HttpSource, vararg sourcePages: Page) = HttpPageLoader(
        chapter = ReaderChapter(Chapter.create()),
        source = source,
        chapterCache = mockk(relaxed = true) {
            coEvery { getPageList(any()) } returns sourcePages.toList()
        },
        appScope = backgroundScope,
        canLoadAhead = { true },
    )

    @Test
    fun `archive pages carry their entry names in reading order`() = runTest {
        val reader = archive(
            ArchiveEntry("chapter/10.jpg", isFile = true),
            ArchiveEntry("chapter/", isFile = false),
            ArchiveEntry("chapter/2.png", isFile = true),
        )

        val pages = ArchivePageLoader(reader).getPages()

        pages.map { it.resourceName } shouldBe listOf("chapter/2.png", "chapter/10.jpg")
    }

    @Test
    fun `folder pages carry their file names in reading order`() = runTest {
        val folder = folder(file("10.jpg"), file("extras", isDirectory = true), file("2.png"))

        val pages = DirectoryPageLoader(folder).getPages()

        pages.map { it.resourceName } shouldBe listOf("2.png", "10.jpg")
    }

    @Test
    fun `epub pages carry the entry names of their images`() = runTest {
        val reader = mockk<EpubReader> {
            every { getImagesFromPages() } returns listOf("OEBPS/images/cover.jpg", "OEBPS/images/p1.jpg")
        }

        val pages = EpubPageLoader(reader).getPages()

        pages.map { it.resourceName } shouldBe listOf("OEBPS/images/cover.jpg", "OEBPS/images/p1.jpg")
    }

    @Test
    fun `downloaded folder pages carry their file names`() = runTest {
        val downloadManager = mockk<DownloadManager> {
            coEvery { getPageFiles(any(), any(), any()) } returns listOf(file("001.jpg"), file("002.jpg"))
        }

        val pages = downloadLoader(folder(), downloadManager).getPages()

        pages.map { it.resourceName } shouldBe listOf("001.jpg", "002.jpg")
    }

    @Test
    fun `downloaded archive pages carry their entry names`() = runTest {
        val archiveFile = file("Chapter 1.cbz")
        mockkStatic(UniFile::archiveReader)
        try {
            every { archiveFile.archiveReader(any()) } returns archive(ArchiveEntry("001.jpg", isFile = true))

            val pages = downloadLoader(archiveFile).getPages()

            pages.map { it.resourceName } shouldBe listOf("001.jpg")
        } finally {
            unmockkStatic(UniFile::archiveReader)
        }
    }

    @Test
    fun `online pages carry the image URLs the source provides`() = runTest {
        val loader = httpLoader(
            mockk(relaxed = true),
            Page(0, "/p/1", "https://cdn.example/1.jpg"),
            Page(1, "/p/2", "https://cdn.example/2.jpg"),
        )

        val pages = loader.getPages()
        loader.recycle()

        pages.map { it.resourceName } shouldBe listOf("https://cdn.example/1.jpg", "https://cdn.example/2.jpg")
    }

    @Test
    fun `online pages carry the image URL once the source resolves it`() = runTest {
        val source = mockk<HttpSource>(relaxed = true) {
            coEvery { getImageUrl(any()) } returns "https://cdn.example/1.jpg"
        }
        val loader = httpLoader(source, Page(0, "/p/1"))

        val page = loader.getPages().single()
        page.statusFlow.first { it == Page.State.Ready }
        loader.recycle()

        page.resourceName shouldBe "https://cdn.example/1.jpg"
    }
}
