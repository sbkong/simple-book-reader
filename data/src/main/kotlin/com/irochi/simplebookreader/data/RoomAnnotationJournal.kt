package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.decodeAnnotation
import com.irochi.simplebookreader.domain.annotation.encodeAnnotation
import com.irochi.simplebookreader.domain.library.BookId

internal class RoomAnnotationJournal(private val dao: PendingAnnotationDao) : AnnotationJournal {
    /** A row that no longer reads as an annotation is left out rather than stopping the book from opening. */
    override suspend fun waiting(book: BookId): List<PageAnnotation> =
        dao.of(book.value).mapNotNull { decodeAnnotation(PageIndex(it.page), it.payload) }

    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) = dao.replace(
        book.value,
        waiting.map { PendingAnnotationRow(NEW_ROW, book.value, it.page.value, encodeAnnotation(it)) },
    )

    private companion object {
        const val NEW_ROW = 0L
    }
}
