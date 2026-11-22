package eu.kanade.tachiyomi.ui.reader.model

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class ReaderPageTest {

    private val chapter = ReaderChapter(Chapter.create().copy(id = 7))

    private fun page(position: Int, resourceName: String?) = ReaderPage(position).also {
        it.chapter = chapter
        it.resourceName = resourceName
    }

    @Test
    fun `identity is the chapter, the position and the resource name`() {
        page(3, "004.jpg").identity shouldBe PageIdentity(chapterId = 7, position = 3, resourceName = "004.jpg")
    }

    @Test
    fun `split halves share the identity of their source image`() {
        val page = page(3, "004.jpg")
        val half = InsertPage(page)

        half.identity shouldBe page.identity
        half.resourceName shouldBe "004.jpg"
    }

    @Test
    fun `fingerprint is the SHA-256 of the source image and stable across reads`() {
        val page = page(0, null).apply { stream = { "abc".byteInputStream() } }

        page.fingerprint() shouldBe "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        page.fingerprint() shouldBe page.fingerprint()
    }

    @Test
    fun `split halves share the fingerprint of their source image`() {
        val page = page(0, null).apply { stream = { "abc".byteInputStream() } }
        val half = InsertPage(page)
        // The online loader swaps the stream when it fetches the image again
        page.stream = { "abd".byteInputStream() }

        half.fingerprint() shouldBe page.fingerprint()
    }

    @Test
    fun `a page without a loaded image has no fingerprint yet`() {
        page(0, null).fingerprint().shouldBeNull()
    }
}
