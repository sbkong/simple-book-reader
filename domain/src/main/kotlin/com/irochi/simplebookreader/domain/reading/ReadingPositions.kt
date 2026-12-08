package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookId

/** Remembers the page each book was last left on. */
interface ReadingPositions {
    suspend fun pageOf(book: BookId): PageIndex?

    suspend fun save(book: BookId, page: PageIndex)
}
