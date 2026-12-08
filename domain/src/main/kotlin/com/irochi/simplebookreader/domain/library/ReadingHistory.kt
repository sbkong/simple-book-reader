package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.Flow

/** Remembers when each book was last opened. */
interface ReadingHistory {
    /** When each book that has ever been opened was last opened, and every later change. */
    fun lastReads(): Flow<Map<BookId, Long>>

    suspend fun opened(book: BookId, at: Long)
}

/**
 * The books read most recently, latest first, at most [limit] of them. A book never opened is not
 * among them, and neither is one that has left the library.
 */
fun recentBooks(books: List<Book>, lastReads: Map<BookId, Long>, limit: Int = RECENT_BOOKS): List<Book> =
    books.filter { it.id in lastReads }.sortedByDescending { lastReads.getValue(it.id) }.take(limit)

/** How many recently read books the library shows. */
const val RECENT_BOOKS = 8
