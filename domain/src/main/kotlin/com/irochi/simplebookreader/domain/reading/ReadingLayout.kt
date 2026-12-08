package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.library.BookId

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

        /**
         * What a book never opened before starts with on this screen: facing pages with the cover
         * alone where an open book fits (a wide screen held sideways), one page anywhere else.
         */
        fun startingOn(screen: ScreenShape): ReadingLayout =
            if (screen.fitsAnOpenBook) DEFAULT.copy(mode = ViewMode.Spread(coverAlone = true)) else DEFAULT
    }
}

/** The size of the screen in density-independent units, as the device reports it. */
data class ScreenShape(val widthDp: Int, val heightDp: Int) {
    /** True for a tablet held sideways: wide enough for two pages and wider than it is tall. */
    val fitsAnOpenBook: Boolean get() = widthDp >= TWO_PAGES_DP && widthDp > heightDp

    private companion object {
        const val TWO_PAGES_DP = 840
    }
}

/** Remembers the layout chosen for each book. */
interface ReadingLayouts {
    suspend fun layoutOf(book: BookId): ReadingLayout?

    suspend fun save(book: BookId, layout: ReadingLayout)
}
