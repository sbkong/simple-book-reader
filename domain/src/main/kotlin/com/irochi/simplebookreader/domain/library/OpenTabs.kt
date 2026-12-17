package com.irochi.simplebookreader.domain.library

/** A book kept open so the reader can come back to it with one touch. */
data class OpenTab(val book: BookId, val format: BookFormat, val title: String)

/**
 * The books the reader has open, in the order they were opened, and the one on screen.
 * When [current] is null the library is on screen and the books stay open.
 */
data class OpenTabs(val tabs: List<OpenTab> = emptyList(), val current: BookId? = null) {
    /** The book on screen, or null when the library is. */
    val shown: OpenTab? get() = tabs.firstOrNull { it.book == current }

    /** Opens the book, or shows it when it is already open. */
    fun opened(tab: OpenTab): OpenTabs =
        if (tabs.any { it.book == tab.book }) copy(current = tab.book) else OpenTabs(tabs + tab, tab.book)

    fun selected(book: BookId): OpenTabs = if (tabs.any { it.book == book }) copy(current = book) else this

    /** Shows the library; the open books stay open. */
    fun library(): OpenTabs = copy(current = null)

    /** Closes a book. Closing the one on screen shows the book after it, or before it when it was the last. */
    fun closed(book: BookId): OpenTabs {
        val at = tabs.indexOfFirst { it.book == book }
        val left = tabs.filterNot { it.book == book }
        val next = if (current == book) (left.getOrNull(at) ?: left.lastOrNull())?.book else current
        return OpenTabs(left, next)
    }

    /**
     * How the app starts with these books of last time: the library on screen, and the book that
     * was on screen offered to go on with.
     */
    fun atHome(): Start = Start(library(), shown)
}

/**
 * How the app starts: its [tabs] with the library on screen, and the book that was being read
 * [offered] to go on with; none where the library was on screen then.
 */
data class Start(val tabs: OpenTabs, val offered: OpenTab?) {
    /** The tabs once the reader goes on with the book offered: it is on screen again. */
    fun goneOn(): OpenTabs = offered?.let { tabs.selected(it.book) } ?: tabs
}
