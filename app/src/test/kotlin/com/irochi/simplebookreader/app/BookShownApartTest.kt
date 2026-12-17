package com.irochi.simplebookreader.app

import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.settings.BorrowedPages
import com.irochi.simplebookreader.app.settings.DrawnBefore
import com.irochi.simplebookreader.app.settings.PensForNow
import com.irochi.simplebookreader.app.settings.PensTried
import com.irochi.simplebookreader.app.settings.SampleKept
import com.irochi.simplebookreader.app.settings.laidOut
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.LayoutDefault
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.PanelPlace
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * A book shown in the settings is shown apart from itself: its pens are tried and not changed,
 * its pages borrowed and given back, and what is drawn on it there written down nowhere. And a
 * book that has no layout of its own takes the one chosen for all books.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookShownApartTest {
    private val book = Book(BookId("b1"), "A book", BookFormat.PDF, PageCount(10), 1L)
    private val line = PageAnnotation.Ink(
        PageIndex(3),
        Stroke(listOf(PagePoint(0.2f, 0.2f), PagePoint(0.6f, 0.2f)), InkColor(-16777216), 0.01f, PenKind.PEN),
    )
    private val facing = ReadingLayout(ViewMode.Spread(coverAlone = true), PageTurnDirection.RIGHT_TO_LEFT)

    @Test
    fun `pens that are tried are the reader's as they stand, and changing them changes only what is tried`() =
        runTest(UnconfinedTestDispatcher()) {
            val own = InMemoryPens()
            own.kept.value = Pens(penOnly = true)
            val tried = PensTried(own)
            val seen = mutableListOf<Pens>()
            val watching = launch { tried.pens().collect { seen += it } }
            assertEquals(listOf(Pens(penOnly = true)), seen)

            val red = Pens(penOnly = true).let { it.copy(more = it.more.copy(side = BoxSide.BOTTOM)) }
            tried.save(red)
            assertEquals(red, seen.last())
            assertEquals(Pens(penOnly = true), own.kept.value, "the reader's own pens are as they were")

            own.kept.value = Pens(penOnly = false, more = MoreTools(side = BoxSide.RIGHT))
            assertEquals(own.kept.value, seen.last(), "changed by the settings, the reader's own are taken anew")
            watching.cancel()
        }

    @Test
    fun `pens kept only for now are kept for now`() = runTest {
        val pens = PensForNow()
        assertEquals(Pens(), pens.pens().first())

        pens.save(Pens(penOnly = true))

        assertEquals(Pens(penOnly = true), pens.pens().first())
    }

    @Test
    fun `what was drawn before is shown, and what is drawn afterwards is written down nowhere`() = runTest {
        val journal = DrawnBefore(listOf(line))

        journal.replace(book.id, emptyList())

        assertEquals(listOf<PageAnnotation>(line), journal.waiting(book.id))
    }

    @Test
    fun `borrowed pages are given back open, and what is hidden of the file's own is hidden there alone`() = runTest {
        val lent = FakePages()
        lent.annotations.inFile += line
        val borrowed = BorrowedPages(lent)
        assertEquals(listOf<PageAnnotation>(line), borrowed.annotations.on(PageIndex(3)).map { it.annotation })

        borrowed.annotations.hide(setOf(FileMark(PageIndex(3), 0)))
        assertEquals(emptyList<PageAnnotation>(), borrowed.annotations.on(PageIndex(3)).map { it.annotation })
        assertEquals(listOf<PageAnnotation>(line), lent.annotations.shown, "the book's own file shows it still")

        borrowed.close()
        assertFalse(lent.closed, "whoever opened the pages closes them")
        assertEquals(lent.pageShapes(cropMargins = false), borrowed.pageShapes(cropMargins = false))
    }

    @Test
    fun `what is kept about a book shown begins where the book is and reaches nothing else`() = runTest {
        val kept = SampleKept(PageIndex(3), facing)
        assertEquals(PageIndex(3), kept.pageOf(book.id))
        assertEquals(facing, kept.layoutOf(book.id))

        kept.save(book.id, PageIndex(5))
        kept.save(book.id, ReadingLayout.DEFAULT)

        assertEquals(PageIndex(5), kept.pageOf(book.id))
        assertEquals(ReadingLayout.DEFAULT, kept.layoutOf(book.id))
        assertNull(SampleKept().pageOf(book.id))
    }

    @Test
    fun `a book with no layout of its own takes the one for all books, and its own once it has one`() = runTest {
        val library = InMemoryLibrary().also { it.add(book) }
        val layouts = InMemoryReadingLayouts()
        val forAll = object : LayoutDefault {
            val chosen = MutableStateFlow<ReadingLayout?>(null)

            override fun layout(): Flow<ReadingLayout?> = chosen

            override suspend fun save(layout: ReadingLayout) {
                chosen.value = layout
            }
        }
        val screens = ReadingLayout.DEFAULT.copy(cropMargins = true)
        val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks(), screens, forAll)
        fun laidOut(reading: ReaderState.Reading) = reading.layout

        assertEquals(screens, laidOut(storage.open(book)), "nothing chosen: as this screen lays a book out")
        forAll.save(facing)
        assertEquals(facing, laidOut(storage.open(book)))
        layouts.layouts[book.id] = ReadingLayout.DEFAULT
        assertEquals(ReadingLayout.DEFAULT, laidOut(storage.open(book)), "its own comes before the one for all")
    }

    @Test
    fun `the choices of the settings stand where they were put, unless the screen is too narrow for side by side`() {
        val left = laidOut(PanelPlace(BoxSide.LEFT, 400), 1280.dp, 800.dp)
        assertTrue(left.sideBySide && left.choicesFirst)
        assertEquals(400.dp, left.size)

        val right = laidOut(PanelPlace(BoxSide.RIGHT, 640), 800.dp, 1200.dp)
        assertTrue(right.sideBySide && !right.choicesFirst)
        assertEquals(560.dp, right.size, "never nearly all of the room")

        val narrow = laidOut(PanelPlace(BoxSide.LEFT, 400), 360.dp, 760.dp)
        assertFalse(narrow.sideBySide || narrow.choicesFirst, "the book over the choices")
        assertNull(narrow.size, "each with half of the room")

        val top = laidOut(PanelPlace(BoxSide.TOP, 300), 360.dp, 760.dp)
        assertTrue(!top.sideBySide && top.choicesFirst)
        assertEquals(300.dp, top.size)
        val bottom = laidOut(PanelPlace(BoxSide.BOTTOM, 640), 1280.dp, 800.dp)
        assertFalse(bottom.sideBySide || bottom.choicesFirst)
        assertEquals(560.dp, bottom.size)
        assertTrue(laidOut(PanelPlace(BoxSide.LEFT, 400), 700.dp, 800.dp).sideBySide, "just wide enough")
    }
}
