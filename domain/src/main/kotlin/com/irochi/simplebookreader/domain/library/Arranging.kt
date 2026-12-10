package com.irochi.simplebookreader.domain.library

/** The order the books of a shelf are shown in. */
enum class BookOrder {
    /** The book added last comes first. */
    ADDED,

    /** The book read last comes first; books never opened follow, the one added last first. */
    READ,

    /** By title, from the front of the alphabet. */
    TITLE,
}

/** Whether a shelf shows its books as covers side by side or as lines one under another. */
enum class ShelfLook { GRID, LIST }

/** How the reader likes the library arranged. It is the same for every shelf. */
data class Arrangement(val order: BookOrder = BookOrder.ADDED, val look: ShelfLook = ShelfLook.GRID) {
    /** The two choices by name, for keeping. */
    fun encoded(): String = "${order.name}$BETWEEN${look.name}"

    companion object {
        /** Reads what [encoded] wrote. Anything missing or not known is as it is before the reader chooses. */
        fun decoded(text: String?): Arrangement {
            val names = text.orEmpty().split(BETWEEN)
            val first = Arrangement()
            return Arrangement(
                BookOrder.entries.firstOrNull { it.name == names.getOrNull(0) } ?: first.order,
                ShelfLook.entries.firstOrNull { it.name == names.getOrNull(1) } ?: first.look,
            )
        }

        private const val BETWEEN = ","
    }
}

/**
 * The books to show: those whose title holds what the reader is [looking for][sought], in the
 * order chosen. Looking for nothing shows them all. Capitals and spaces make no difference, so
 * "deeplearning" finds "Deep Learning".
 */
fun arranged(books: List<Book>, sought: String, order: BookOrder, lastReads: Map<BookId, Long>): List<Book> {
    val wanted = plain(sought)
    val found = books.filter { plain(it.title).contains(wanted) }
    return when (order) {
        BookOrder.ADDED -> found.sortedByDescending { it.addedAt }
        BookOrder.READ -> found.sortedWith(lastReadFirst(lastReads))
        BookOrder.TITLE -> found.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }
}

/** The book read last first; books never opened after them, the one added last first. */
private fun lastReadFirst(lastReads: Map<BookId, Long>): Comparator<Book> =
    compareByDescending<Book> { lastReads[it.id] ?: NEVER }.thenByDescending { it.addedAt }

/** A title or a search as compared: without spaces and without regard to capitals. */
private fun plain(text: String): String = text.filterNot { it.isWhitespace() }.lowercase()

/** Earlier than any book was ever read. */
private const val NEVER = Long.MIN_VALUE
