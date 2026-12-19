package com.irochi.simplebookreader.app.epub

/** Names UI tests use to find parts of the EPUB reader screen. */
object EpubTags {
    /** The picture of the pages being left, held over the pages while they turn. */
    const val TURNING = "epub-turning"
    /** The button that begins drawing on the pages, the tools while drawing, and the area drawn on. */
    const val INK = "epub-ink"
    const val INK_BAR = "epub-ink-bar"
    const val INK_AREA = "epub-ink-area"
    const val KEPT_INK = "epub-kept-ink"
    const val INK_UNDO = "epub-ink-undo"
    const val INK_DONE = "epub-ink-done"

    fun inkTool(tool: InkTool) = "epub-ink-tool-${tool.name}"

    /** Shown over the pages until their text is on screen. */
    const val LOADING = "epub-loading"
    const val PROGRESS = "epub-progress"
    const val TEXT_OPTIONS = "epub-text-options"
    const val PAGES = "epub-pages"
    const val NOTES_MENU = "epub-notes-menu"
    const val HIGHLIGHT_NOTE = "epub-highlight-note"
}
