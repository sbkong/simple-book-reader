package com.irochi.simplebookreader.domain.library

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.annotation.after
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import kotlinx.coroutines.flow.first

/**
 * What changing the pages of a book's file came to: how many pages the book has now, and how tall
 * the page the change was about was for its width before it.
 */
data class PagesWritten(val pageCount: PageCount, val shape: Float)

/**
 * Changes the pages in a book's own file, the library's copy. Null when it cannot be done; the file
 * is then as it was. The file as it was before the change is kept beside it, under the same name
 * with [BEFORE_PAGE_EDIT] added, until the next change.
 */
fun interface PageWriter {
    suspend fun write(book: Book, edit: PageEdit): PagesWritten?

    /** Puts the file back as it was before the last change. False when that is not kept, or cannot be done. */
    suspend fun putBack(book: Book): Boolean = false
}

/** What is added to a book file's name for the copy kept of it from before its pages were last changed. */
const val BEFORE_PAGE_EDIT = ".before-edit"

/** Where everything is kept that goes by the number of a page, and what makes a book's cover. */
class PageKeepers(
    val library: Library,
    val files: BookFiles,
    val covers: BookCovers,
    val bookmarks: Bookmarks,
    val positions: ReadingPositions,
)

/**
 * Puts a blank page into a book, takes a page out, or turns one on its side. The change is made in
 * the library's copy of the file, and everything kept by page number follows the pages: what the
 * reader drew, the file's own annotations they erased, bookmarks, and the page being read.
 */
class EditPages(private val writer: PageWriter, private val kept: PageKeepers) {
    /** Each book as it was before its pages were last changed, for as long as the app runs. */
    private val before = mutableMapOf<BookId, Before>()

    /**
     * The book as it is afterwards, or null when the change could not be made; nothing has changed
     * then. [journal] is where this book's annotations are kept as it is open now.
     */
    suspend operator fun invoke(book: Book, edit: PageEdit, journal: AnnotationJournal): Book? {
        val possible = book.format == BookFormat.PDF && edit.fits(book.pageCount)
        val was = asItIs(book, journal)
        val written = writer.takeIf { possible }?.write(book, edit) ?: return null
        before[book.id] = was
        journal.replace(book.id, was.notes.mapNotNull { it.after(edit, written.shape) })
        journal.hide(book.id, was.hidden.mapNotNull { it.after(edit) }.toSet())
        moveBookmarks(book.id, edit)
        was.position?.let { kept.positions.save(book.id, edit.placeOf(it) ?: it) }
        val after = book.copy(pageCount = written.pageCount)
        kept.library.add(after)
        if (edit.changesTheFront) kept.covers.create(book.id, kept.files.locate(book.id, book.format), book.format)
        return after
    }

    /** Whether the last change to this book's pages can still be taken back. */
    fun canTakeBack(book: BookId): Boolean = book in before

    /**
     * Takes back the last change to the book's pages: the file, and everything kept by page
     * number, are as they were before it. The book as it is again, or null when there is no
     * change to take back or the file could not be put back; nothing has changed then.
     */
    suspend fun takeBack(book: BookId, journal: AnnotationJournal): Book? {
        val was = before[book]?.takeIf { writer.putBack(it.book) } ?: return null
        before -= book
        journal.replace(book, was.notes)
        journal.hide(book, was.hidden)
        pageBookmarks(book).forEach { kept.bookmarks.remove(it) }
        was.bookmarks.forEach { kept.bookmarks.add(it) }
        was.position?.let { kept.positions.save(book, it) }
        kept.library.add(was.book)
        kept.covers.create(book, kept.files.locate(book, was.book.format), was.book.format)
        return was.book
    }

    private suspend fun asItIs(book: Book, journal: AnnotationJournal) = Before(
        book,
        journal.waiting(book.id),
        journal.hidden(book.id),
        pageBookmarks(book.id),
        kept.positions.pageOf(book.id),
    )

    private suspend fun pageBookmarks(book: BookId): List<Bookmark> =
        kept.bookmarks.of(book).first().filter { it.place is BookmarkPlace.Page }

    /** Bookmarks go with their pages. Those that move are all taken off first, so none lands on another's place. */
    private suspend fun moveBookmarks(book: BookId, edit: PageEdit) {
        val moving = kept.bookmarks.of(book).first().mapNotNull { mark ->
            val page = (mark.place as? BookmarkPlace.Page)?.page
            page?.takeIf { edit.placeOf(it) != it }?.let { mark to edit.placeOf(it) }
        }
        moving.forEach { (mark, _) -> kept.bookmarks.remove(mark) }
        moving.forEach { (mark, to) ->
            to?.let { kept.bookmarks.add(Bookmark(book, BookmarkPlace.Page(it), mark.createdAt)) }
        }
    }
}

/** A book and everything kept by its page numbers, as they were before its pages were changed. */
private class Before(
    val book: Book,
    val notes: List<PageAnnotation>,
    val hidden: Set<FileMark>,
    val bookmarks: List<Bookmark>,
    val position: PageIndex?,
)
