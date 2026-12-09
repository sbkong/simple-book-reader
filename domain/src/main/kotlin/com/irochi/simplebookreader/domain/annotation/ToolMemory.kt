package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.library.BookId

/**
 * Remembers the tool the reader last had in hand, and in which book. Going back to that book,
 * also after the app was closed, the reader finds the same tool; any other book starts afresh.
 * The tool is kept by its name.
 */
interface ToolMemory {
    /** The tool last in hand in [book], or null when the last book annotated was another one, or none. */
    suspend fun lastIn(book: BookId): String?

    suspend fun keep(book: BookId, tool: String)
}

/** For where nothing needs remembering. */
object NoToolMemory : ToolMemory {
    override suspend fun lastIn(book: BookId): String? = null

    override suspend fun keep(book: BookId, tool: String) = Unit
}
