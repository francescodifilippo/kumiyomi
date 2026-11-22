package kumiyomi.readerplugin.api

/**
 * A reader function a plugin uses. A plugin lists the capabilities it uses in its manifest, by name, and the app
 * grants only those.
 */
enum class Capability {
    PAGE_CONTEXT,
    OVERLAY_REGIONS,
    READER_MENU_ACTIONS,
    SPEECH,
    FRAME_FOCUS,
    CHAPTER_FILES,
    CHAPTER_DOCUMENTS,
    SAF_IMPORT,
    SOURCE_IMAGE_BYTES,
    BACKGROUND_WORK,
    NETWORK,
}
