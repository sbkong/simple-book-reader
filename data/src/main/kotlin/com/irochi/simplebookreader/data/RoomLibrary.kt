package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFingerprints
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ReadingHistory
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomLibrary(private val dao: BookDao) : Library {
    override suspend fun add(book: Book) = dao.upsert(book.toRow())

    override suspend fun find(id: BookId): Book? = dao.find(id.value)?.toBook()

    override suspend fun remove(id: BookId) = dao.delete(id.value)

    override fun books(): Flow<List<Book>> = dao.all().map { rows -> rows.map { it.toBook() } }
}

internal class RoomBookFingerprints(private val dao: BookFingerprintDao) : BookFingerprints {
    override suspend fun of(book: BookId): String? = dao.of(book.value)

    override suspend fun save(book: BookId, fingerprint: String) =
        dao.upsert(BookFingerprintRow(book.value, fingerprint))
}

internal class RoomReadingHistory(private val dao: BookDao) : ReadingHistory {
    override fun lastReads(): Flow<Map<BookId, Long>> =
        dao.reads().map { rows -> rows.associate { BookId(it.bookId) to it.lastReadAt } }

    override suspend fun opened(book: BookId, at: Long) = dao.upsert(BookReadRow(book.value, at))
}

internal class RoomReadingPositions(private val dao: ReadingPositionDao) : ReadingPositions {
    override suspend fun pageOf(book: BookId): PageIndex? = dao.pageOf(book.value)?.let(::PageIndex)

    override suspend fun save(book: BookId, page: PageIndex) =
        dao.upsert(ReadingPositionRow(book.value, page.value))
}

private fun Book.toRow() = BookRow(id.value, title, format.name, pageCount.value, addedAt)

// Rows are written only by toRow, so a row that does not map back means the database is damaged.
private fun BookRow.toBook() = Book(BookId(id), title, BookFormat.valueOf(format), PageCount(pageCount), addedAt)
