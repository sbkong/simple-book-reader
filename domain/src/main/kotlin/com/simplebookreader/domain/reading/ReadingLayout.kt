package com.simplebookreader.domain.reading

import com.simplebookreader.domain.library.BookId

/** How one book is laid out on screen. Each book keeps its own. */
data class ReadingLayout(
    val mode: ViewMode,
    val direction: PageTurnDirection,
    /** Leave out the empty margins so the content fills the screen. The file itself is never changed. */
    val cropMargins: Boolean = false,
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
