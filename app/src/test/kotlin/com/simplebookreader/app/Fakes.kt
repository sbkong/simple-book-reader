package com.simplebookreader.app

import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFiles
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ImportCandidate
import com.simplebookreader.domain.library.Library
import com.simplebookreader.domain.library.StoredBookFile
import com.simplebookreader.domain.reading.ReadingPositions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class InMemoryLibrary : Library {
    private val all = MutableStateFlow(emptyList<Book>())
    override suspend fun add(book: Book) {
        all.value = (all.value.filterNot { it.id == book.id } + book).sortedByDescending { it.addedAt }
    }

    override suspend fun find(id: BookId): Book? = all.value.firstOrNull { it.id == id }

    override fun books(): Flow<List<Book>> = all
}

class InMemoryReadingPositions : ReadingPositions {
    val pages = mutableMapOf<BookId, PageIndex>()
    override suspend fun pageOf(book: BookId): PageIndex? = pages[book]

    override suspend fun save(book: BookId, page: PageIndex) {
        pages[book] = page
    }
}

class InMemoryBookFiles(private val readable: Boolean = true) : BookFiles {
    override suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile? =
        if (readable) locate(id, format) else null

    override suspend fun delete(id: BookId) = Unit

    override fun locate(id: BookId, format: BookFormat) = StoredBookFile("/books/${id.value}.${format.extension}")
}
