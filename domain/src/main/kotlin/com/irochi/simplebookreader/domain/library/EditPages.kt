package com.irochi.simplebookreader.domain.library

import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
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
 * is then as it was.
 */
fun interface PageWriter {
    suspend fun write(book: Book, edit: PageEdit): PagesWritten?
}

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
    /**
     * The book as it is afterwards, or null when the change could not be made; nothing has changed
     * then. [journal] is where this book's annotations are kept as it is open now.
     */
    suspend operator fun invoke(book: Book, edit: PageEdit, journal: AnnotationJournal): Book? {
        val possible = book.format == BookFormat.PDF && edit.fits(book.pageCount)
        val written = writer.takeIf { possible }?.write(book, edit) ?: return null
        journal.replace(book.id, journal.waiting(book.id).mapNotNull { it.after(edit, written.shape) })
        journal.hide(book.id, journal.hidden(book.id).mapNotNull { it.after(edit) }.toSet())
        moveBookmarks(book.id, edit)
        kept.positions.pageOf(book.id)?.let { kept.positions.save(book.id, edit.placeOf(it) ?: it) }
        val after = book.copy(pageCount = written.pageCount)
        kept.library.add(after)
        if (edit.changesTheFront) kept.covers.create(book.id, kept.files.locate(book.id, book.format), book.format)
        return after
    }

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
