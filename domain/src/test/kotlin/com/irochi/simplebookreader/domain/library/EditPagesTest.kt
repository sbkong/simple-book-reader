package com.irochi.simplebookreader.domain.library

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EditPagesTest {
    private val book = Book(BookId("b"), "Notes", BookFormat.PDF, PageCount(5), 1L)

    private class Journal : AnnotationJournal {
        var notes = emptyList<PageAnnotation>()
        var hiddenMarks = emptySet<FileMark>()

        override suspend fun waiting(book: BookId) = notes

        override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) {
            notes = waiting
        }

        override suspend fun hidden(book: BookId) = hiddenMarks

        override suspend fun hide(book: BookId, marks: Set<FileMark>) {
            hiddenMarks = marks
        }
    }

    private class Marks : Bookmarks {
        val kept = MutableStateFlow(emptyList<Bookmark>())

        override fun of(book: BookId): Flow<List<Bookmark>> = kept

        override suspend fun add(bookmark: Bookmark) {
            check(kept.value.none { it.place == bookmark.place }) { "two bookmarks on one place" }
            kept.value += bookmark
        }

        override suspend fun remove(bookmark: Bookmark) {
            kept.value -= bookmark
        }
    }

    private class Positions(var page: PageIndex?) : ReadingPositions {
        override suspend fun pageOf(book: BookId) = page

        override suspend fun save(book: BookId, page: PageIndex) {
            this.page = page
        }
    }

    private class Shelf : Library {
        val added = mutableListOf<Book>()

        override suspend fun add(book: Book) {
            added += book
        }

        override suspend fun find(id: BookId): Book? = added.lastOrNull { it.id == id }

        override suspend fun remove(id: BookId) = Unit

        override fun books(): Flow<List<Book>> = flowOf(added)
    }

    private val journal = Journal()
    private val marks = Marks()
    private val positions = Positions(PageIndex(3))
    private val shelf = Shelf()
    private val covers = Covers(without = emptySet(), drawable = setOf(book.id))
    private val written = mutableListOf<PageEdit>()
    private var writes = true
    private var putBack = 0
    private val writer = object : PageWriter {
        override suspend fun write(book: Book, edit: PageEdit): PagesWritten? {
            written += edit
            return PagesWritten(edit.countAfter(book.pageCount), shape = 1.5f).takeIf { writes }
        }

        override suspend fun putBack(book: Book): Boolean = writes.also { if (it) putBack++ }
    }
    private val edit = EditPages(writer, PageKeepers(shelf, Copies, covers, marks, positions))

    private fun note(page: Int) = PageAnnotation.Note(PageIndex(page), PagePoint(0.5f, 0.5f), "on $page")

    private fun bookmark(page: Int, at: Long) = Bookmark(book.id, BookmarkPlace.Page(PageIndex(page)), at)

    @Test
    fun `taking a page out takes what was on it and moves the rest up`() = runTest {
        journal.notes = listOf(note(1), note(2), note(4))
        journal.hiddenMarks = setOf(FileMark(PageIndex(2), 0), FileMark(PageIndex(3), 1))
        marks.kept.value = listOf(bookmark(1, 10), bookmark(2, 20), bookmark(3, 30))

        val after = edit(book, PageEdit.Remove(PageIndex(2)), journal)

        assertEquals(book.copy(pageCount = PageCount(4)), after)
        assertEquals(listOf(after), shelf.added)
        assertEquals(listOf(note(1), note(4).copy(page = PageIndex(3))), journal.notes)
        assertEquals(setOf(FileMark(PageIndex(2), 1)), journal.hiddenMarks)
        assertEquals(setOf(bookmark(1, 10), bookmark(2, 30)), marks.kept.value.toSet())
        assertEquals(PageIndex(2), positions.page)
        assertTrue(covers.asked.isEmpty(), "the first page is as it was")
    }

    @Test
    fun `a blank page put in moves everything behind it back, bookmarks one after another`() = runTest {
        journal.notes = listOf(note(0), note(1))
        marks.kept.value = listOf(bookmark(1, 10), bookmark(2, 20))

        val after = edit(book, PageEdit.AddBlank(PageIndex(1), after = false), journal)

        assertEquals(PageCount(6), after?.pageCount)
        assertEquals(listOf(note(0), note(1).copy(page = PageIndex(2))), journal.notes)
        assertEquals(setOf(bookmark(2, 10), bookmark(3, 20)), marks.kept.value.toSet())
        assertEquals(PageIndex(4), positions.page)
    }

    @Test
    fun `the page being read that is taken out leaves the reader where they were`() = runTest {
        edit(book, PageEdit.Remove(PageIndex(3)), journal)

        assertEquals(PageIndex(3), positions.page, "the reader's screen brings it within the book")
    }

    @Test
    fun `a change to the first page makes the cover anew`() = runTest {
        edit(book, PageEdit.Rotate(PageIndex(0), clockwise = true), journal)

        assertEquals(listOf(book.id), covers.asked)
        assertEquals(StoredBookFile("/books/b.PDF"), covers.made[book.id])
    }

    @Test
    fun `turning a page turns what was drawn on it by the shape the page had`() = runTest {
        journal.notes = listOf(PageAnnotation.Note(PageIndex(2), PagePoint(0.25f, 0.75f), "pin"))

        edit(book, PageEdit.Rotate(PageIndex(2), clockwise = true), journal)

        val pin = journal.notes.single() as PageAnnotation.Note
        assertEquals(0.25f, pin.at.x, 0.0001f)
        assertEquals(0.25f, pin.at.y, 0.0001f)
    }

    @Test
    fun `when the file cannot be changed nothing else is`() = runTest {
        writes = false
        journal.notes = listOf(note(4))
        marks.kept.value = listOf(bookmark(4, 10))

        assertNull(edit(book, PageEdit.Remove(PageIndex(0)), journal))

        assertEquals(listOf(note(4)), journal.notes)
        assertEquals(listOf(bookmark(4, 10)), marks.kept.value)
        assertEquals(PageIndex(3), positions.page)
        assertTrue(shelf.added.isEmpty())
    }

    @Test
    fun `a change that does not fit the book is not tried, and an EPUB has no pages to change`() = runTest {
        assertNull(edit(book, PageEdit.Remove(PageIndex(9)), journal))
        assertNull(edit(book.copy(pageCount = PageCount(1)), PageEdit.Remove(PageIndex(0)), journal))
        assertNull(edit(book.copy(format = BookFormat.EPUB), PageEdit.Rotate(PageIndex(0), clockwise = true), journal))

        assertTrue(written.isEmpty())
    }

    @Test
    fun `a bookmark that is not on a page is left alone and a reader with no place stays without`() = runTest {
        val elsewhere = Bookmark(book.id, BookmarkPlace.Epub(EpubLocation("{}", 0.5f)), 5)
        marks.kept.value = listOf(elsewhere)
        positions.page = null

        edit(book, PageEdit.AddBlank(PageIndex(0), after = false), journal)

        assertEquals(listOf(elsewhere), marks.kept.value)
        assertNull(positions.page)
    }

    @Test
    fun `the last change can be taken back and everything is as it was before it`() = runTest {
        journal.notes = listOf(note(1), note(2), note(4))
        journal.hiddenMarks = setOf(FileMark(PageIndex(2), 0), FileMark(PageIndex(3), 1))
        val elsewhere = Bookmark(book.id, BookmarkPlace.Epub(EpubLocation("{}", 0.5f)), 5)
        marks.kept.value = listOf(bookmark(1, 10), bookmark(2, 20), bookmark(3, 30), elsewhere)
        assertFalse(edit.canTakeBack(book.id))
        edit(book, PageEdit.Remove(PageIndex(2)), journal)
        assertTrue(edit.canTakeBack(book.id))

        val back = edit.takeBack(book.id, journal)

        assertEquals(book, back)
        assertEquals(1, putBack)
        assertEquals(listOf(note(1), note(2), note(4)), journal.notes)
        assertEquals(setOf(FileMark(PageIndex(2), 0), FileMark(PageIndex(3), 1)), journal.hiddenMarks)
        assertEquals(setOf(bookmark(1, 10), bookmark(2, 20), bookmark(3, 30), elsewhere), marks.kept.value.toSet())
        assertEquals(PageIndex(3), positions.page)
        assertEquals(book, shelf.added.last())
        assertEquals(listOf(book.id), covers.asked, "the cover is made anew in case the first page was changed")
        assertFalse(edit.canTakeBack(book.id), "only the last change is kept")
    }

    @Test
    fun `only the last of several changes is taken back`() = runTest {
        val longer = checkNotNull(edit(book, PageEdit.AddBlank(PageIndex(0), after = true), journal))
        edit(longer, PageEdit.AddBlank(PageIndex(0), after = true), journal)

        assertEquals(longer, edit.takeBack(book.id, journal))
        assertNull(edit.takeBack(book.id, journal))
    }

    @Test
    fun `nothing is taken back before a change, after one that failed, or when the file stays`() = runTest {
        assertNull(edit.takeBack(book.id, journal))

        writes = false
        edit(book, PageEdit.Remove(PageIndex(0)), journal)
        assertFalse(edit.canTakeBack(book.id))

        writes = true
        journal.notes = listOf(note(4))
        edit(book, PageEdit.Remove(PageIndex(0)), journal)
        writes = false
        assertNull(edit.takeBack(book.id, journal))
        assertEquals(listOf(note(4).copy(page = PageIndex(3))), journal.notes, "nothing is put back halfway")
        assertTrue(edit.canTakeBack(book.id))
    }
}
