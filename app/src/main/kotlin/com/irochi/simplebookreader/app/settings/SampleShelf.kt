package com.irochi.simplebookreader.app.settings

import com.irochi.simplebookreader.app.reader.PageSource
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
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
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A library of one book, the sample: it is not among the reader's books, and nothing is added to it. */
internal class SampleLibrary(private val book: Book) : Library {
    override suspend fun add(book: Book) = Unit

    override suspend fun find(id: BookId): Book? = book.takeIf { it.id == id }

    override suspend fun remove(id: BookId) = Unit

    override fun books(): Flow<List<Book>> = flowOf(listOf(book))
}

/**
 * What is kept about the book the settings show while they are open, and nowhere but in memory:
 * the page it was left on, how it is laid out, and its bookmarks. Nothing of it reaches the
 * reader's own books or what is kept about them, also when the book shown is one of those.
 */
internal class SampleKept(private var page: PageIndex? = null, private var layout: ReadingLayout? = null) :
    ReadingPositions, ReadingLayouts, Bookmarks {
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

/**
 * What the reader drew on a book before the settings were opened from it, for the settings to
 * show the book with it. What is drawn there afterwards, or rubbed out, is written down nowhere.
 */
internal class DrawnBefore(private val drawn: List<PageAnnotation>) : AnnotationJournal {
    override suspend fun waiting(book: BookId): List<PageAnnotation> = drawn

    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) = Unit
}

/**
 * The reader's pens as they stand, to try and not to change: a pen changed here is changed here
 * alone, until the reader's own are changed, as by the settings, and are taken anew.
 */
internal class PensTried(private val own: PenSettings) : PenSettings {
    private val tried = MutableStateFlow<Pens?>(null)

    override fun pens(): Flow<Pens> = channelFlow {
        launch { own.pens().collect { tried.value = it } }
        tried.filterNotNull().collect { send(it) }
    }

    override suspend fun save(pens: Pens) {
        tried.value = pens
    }
}

/**
 * The pages of a book that is open elsewhere, to show it a second time: closing this leaves them
 * open for whoever opened them, and what is hidden of the file's own annotations here is hidden
 * here alone.
 */
internal class BorrowedPages(private val lent: PageSource) : PageSource by lent {
    override val annotations: AnnotationFile = SeenApart(lent.annotations)

    override fun close() = Unit
}

/** A file's own annotations as their owner shows them, less what is hidden here. */
private class SeenApart(private val file: AnnotationFile) : AnnotationFile {
    private var hidden: Set<FileMark> = emptySet()

    override suspend fun on(page: PageIndex): List<SavedAnnotation> = file.on(page).filter { it.mark !in hidden }

    override suspend fun hide(marks: Set<FileMark>) {
        hidden = marks
    }
}
