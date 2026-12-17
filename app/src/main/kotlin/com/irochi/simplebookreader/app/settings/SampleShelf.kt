package com.irochi.simplebookreader.app.settings

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ReadingLayouts
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update

/** A library of one book, the sample: it is not among the reader's books, and nothing is added to it. */
internal class SampleLibrary(private val book: Book) : Library {
    override suspend fun add(book: Book) = Unit

    override suspend fun find(id: BookId): Book? = book.takeIf { it.id == id }

    override suspend fun remove(id: BookId) = Unit

    override fun books(): Flow<List<Book>> = flowOf(listOf(book))
}

/**
 * What is kept about the sample book while the settings are open, and nowhere but in memory: the
 * page it was left on, how it is laid out, and its bookmarks. Nothing of it reaches the reader's
 * own books or what is kept about them.
 */
internal class SampleKept : ReadingPositions, ReadingLayouts, Bookmarks {
    private var page: PageIndex? = null
    private var layout: ReadingLayout? = null
    private val marks = MutableStateFlow(emptyList<Bookmark>())

    override suspend fun pageOf(book: BookId): PageIndex? = page

    override suspend fun save(book: BookId, page: PageIndex) {
        this.page = page
    }

    override suspend fun layoutOf(book: BookId): ReadingLayout? = layout

    override suspend fun save(book: BookId, layout: ReadingLayout) {
        this.layout = layout
    }

    override fun of(book: BookId): Flow<List<Bookmark>> = marks

    override suspend fun add(bookmark: Bookmark) = marks.update { it + bookmark }

    override suspend fun remove(bookmark: Bookmark) = marks.update { it - bookmark }
}

/** What is drawn on the sample book is written down nowhere: it is gone when the settings are left. */
internal object NothingWrittenDown : AnnotationJournal {
    override suspend fun waiting(book: BookId): List<PageAnnotation> = emptyList()

    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) = Unit
}

/** Pens that are kept only for as long as they are used, where the reader's own are not at hand. */
internal class PensForNow : PenSettings {
    private val kept = MutableStateFlow(Pens())

    override fun pens(): Flow<Pens> = kept

    override suspend fun save(pens: Pens) {
        kept.value = pens
    }
}
