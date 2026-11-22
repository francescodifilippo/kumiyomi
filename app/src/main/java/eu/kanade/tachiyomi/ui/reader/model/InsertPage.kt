package eu.kanade.tachiyomi.ui.reader.model

class InsertPage(val parent: ReaderPage) : ReaderPage(parent.index, parent.url, parent.imageUrl) {

    override var chapter: ReaderChapter = parent.chapter

    override val identity: PageIdentity
        get() = parent.identity

    override fun fingerprint() = parent.fingerprint()

    init {
        status = State.Ready
        stream = parent.stream
        resourceName = parent.resourceName
    }
}
