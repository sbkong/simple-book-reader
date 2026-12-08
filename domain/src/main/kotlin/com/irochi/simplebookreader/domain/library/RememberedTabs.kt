package com.irochi.simplebookreader.domain.library

/**
 * Which books were open when the app was last used, in order, and which one was on screen. Only
 * the books' ids are kept: what a book is called is read from the library when the tabs come back.
 */
data class RememberedTabs(val books: List<BookId> = emptyList(), val current: BookId? = null) {
    /**
     * The tabs to open again: the remembered books that are still in the library, under the names
     * they have now. If the book that was on screen is gone, the library is shown.
     */
    fun among(library: List<Book>): OpenTabs {
        val byId = library.associateBy { it.id }
        val open = books.distinct().mapNotNull(byId::get).map { OpenTab(it.id, it.format, it.title) }
        return OpenTabs(open, current?.takeIf { shown -> open.any { it.book == shown } })
    }

    /** One line for the book on screen (empty when the library is), then one line for each open book. */
    fun encoded(): String = (listOf(current?.value.orEmpty()) + books.map { it.value }).joinToString("\n")

    companion object {
        /** Reads what [encoded] wrote. Nothing saved yet means no book is open. */
        fun decoded(text: String?): RememberedTabs {
            val lines = text?.split("\n").orEmpty()
            val current = lines.firstOrNull()?.takeIf { it.isNotEmpty() }?.let(::BookId)
            return RememberedTabs(lines.drop(1).filter { it.isNotEmpty() }.map(::BookId), current)
        }
    }
}

/** What is worth remembering of the open books. */
fun OpenTabs.remembered() = RememberedTabs(tabs.map { it.book }, current)

/** Keeps the open books from one use of the app to the next. */
interface TabMemory {
    suspend fun remembered(): RememberedTabs

    suspend fun remember(tabs: RememberedTabs)
}
