package com.simplebookreader.domain.reading

import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.BookId

/** Remembers the page each book was last left on. */
interface ReadingPositions {
    suspend fun pageOf(book: BookId): PageIndex?

    suspend fun save(book: BookId, page: PageIndex)
}
