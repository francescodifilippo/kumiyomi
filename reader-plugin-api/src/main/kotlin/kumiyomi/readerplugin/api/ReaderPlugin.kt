package kumiyomi.readerplugin.api

/**
 * The entry point of a reader plugin. The app instantiates the class named in the manifest through its public
 * no-argument constructor, and only once the user trusts the plugin and enables it.
 *
 * The app calls these methods off the main thread, one at a time, in lifecycle order: session opened, then pages
 * ready and disposed, then session closed. A page can be ready again after it was disposed.
 */
interface ReaderPlugin {

    /** The reader opened. */
    fun onSessionOpened() {}

    /** The reader shows [page]. The plugin describes what it adds to the page. */
    fun onPageReady(page: PageContext): PageContribution = PageContribution()

    /** The reader no longer shows [page], so work and data for it can be released. */
    fun onPageDisposed(page: PageIdentity) {}

    /** The reader closed. */
    fun onSessionClosed() {}
}
