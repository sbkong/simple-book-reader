package com.simplebookreader.domain.reading

import com.simplebookreader.domain.library.BookId

/** What a page is sized to when it is first shown: all of it visible, or as wide as the screen. */
enum class PageFit { WHOLE_PAGE, WIDTH }

/** How one book is laid out on screen. Each book keeps its own. */
data class ReadingLayout(
    val mode: ViewMode,
    val direction: PageTurnDirection,
    /** Leave out the empty margins so the content fills the screen. The file itself is never changed. */
    val cropMargins: Boolean = false,
    val fit: PageFit = PageFit.WHOLE_PAGE,
) {
    companion object {
        /** What a book uses until the reader chooses otherwise. */
        val DEFAULT = ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT)
    }
}

/** Remembers the layout chosen for each book. */
interface ReadingLayouts {
    suspend fun layoutOf(book: BookId): ReadingLayout?

    suspend fun save(book: BookId, layout: ReadingLayout)
}
