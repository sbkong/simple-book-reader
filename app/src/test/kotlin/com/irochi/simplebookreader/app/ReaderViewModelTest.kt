package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    private val library = InMemoryLibrary()
    private val positions = InMemoryReadingPositions()
    private val layouts = InMemoryReadingLayouts()
    private val bookmarks = InMemoryBookmarks()
    private val tenPages = Book(BookId("b10"), "Ten", BookFormat.PDF, PageCount(10), addedAt = 2L)
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), addedAt = 1L)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun reader(of: Book = book) =
        ReaderViewModel(of.id, ReaderStorage(library, positions, layouts, bookmarks), now = { 42L })

    private fun shown(viewModel: ReaderViewModel): List<Int> =
        (viewModel.state.value as ReaderState.Reading).visible.map { it.pageNumber }

    private fun pageOf(viewModel: ReaderViewModel): PageIndex =
        (viewModel.state.value as ReaderState.Reading).page

    @Test
    fun `a book never read opens on its first page`() = runTest {
        library.add(book)

        val expected = ReaderState.Reading(book, PageIndex(0), ReadingLayout.DEFAULT, emptyList())
        assertEquals(expected, reader().state.value)
    }

    @Test
    fun `a book read before opens where the reader stopped`() = runTest {
        library.add(book)
        positions.pages[book.id] = PageIndex(2)

        assertEquals(PageIndex(2), pageOf(reader()))
    }

    @Test
    fun `turning pages moves through the book and remembers the page`() = runTest {
        library.add(book)
        val viewModel = reader()

        viewModel.next()
        assertEquals(PageIndex(1), pageOf(viewModel))
        assertEquals(PageIndex(1), positions.pages[book.id])

        viewModel.previous()
        assertEquals(PageIndex(0), pageOf(viewModel))
        assertEquals(PageIndex(0), positions.pages[book.id])
    }

    @Test
    fun `turning stops at both ends of the book`() = runTest {
        library.add(book)
        val viewModel = reader()

        viewModel.previous()
        assertEquals(PageIndex(0), pageOf(viewModel))

        repeat(5) { viewModel.next() }
        assertEquals(PageIndex(2), pageOf(viewModel))
    }

    @Test
    fun `a book reopens in the layout the reader chose for it`() = runTest {
        library.add(tenPages)
        positions.pages[tenPages.id] = PageIndex.ofPageNumber(5)
        layouts.layouts[tenPages.id] =
            ReadingLayout(ViewMode.Spread(coverAlone = true), PageTurnDirection.RIGHT_TO_LEFT)

        val viewModel = reader(tenPages)

        assertEquals(listOf(4, 5), shown(viewModel))
        assertEquals(PageTurnDirection.RIGHT_TO_LEFT, (viewModel.state.value as ReaderState.Reading).layout.direction)
    }

    @Test
    fun `switching to two pages keeps the page being read on screen and is remembered`() = runTest {
        library.add(tenPages)
        positions.pages[tenPages.id] = PageIndex.ofPageNumber(5)
        val viewModel = reader(tenPages)

        viewModel.show(ViewMode.Spread(coverAlone = true))

        assertEquals(listOf(4, 5), shown(viewModel))
        assertEquals(ViewMode.Spread(coverAlone = true), layouts.layouts[tenPages.id]?.mode)
        assertEquals(PageIndex.ofPageNumber(4), positions.pages[tenPages.id])
    }

    @Test
    fun `two pages turn together or one at a time depending on the view`() = runTest {
        library.add(tenPages)
        val viewModel = reader(tenPages)

        viewModel.show(ViewMode.Spread(coverAlone = true))
        viewModel.next()
        viewModel.next()
        assertEquals(listOf(4, 5), shown(viewModel))

        viewModel.show(ViewMode.SlidingSpread)
        viewModel.next()
        assertEquals(listOf(5, 6), shown(viewModel))
        viewModel.previous()
        assertEquals(listOf(4, 5), shown(viewModel))
    }

    @Test
    fun `the reading direction is remembered`() = runTest {
        library.add(tenPages)
        val viewModel = reader(tenPages)

        viewModel.read(PageTurnDirection.RIGHT_TO_LEFT)

        assertEquals(PageTurnDirection.RIGHT_TO_LEFT, layouts.layouts[tenPages.id]?.direction)
        assertEquals(PageTurnDirection.RIGHT_TO_LEFT, (viewModel.state.value as ReaderState.Reading).layout.direction)
    }

    @Test
    fun `cropping margins is a choice remembered with the book`() = runTest {
        library.add(tenPages)
        val viewModel = reader(tenPages)
        assertEquals(false, (viewModel.state.value as ReaderState.Reading).layout.cropMargins)

        viewModel.cropMargins(true)

        assertEquals(true, (viewModel.state.value as ReaderState.Reading).layout.cropMargins)
        assertEquals(true, layouts.layouts[tenPages.id]?.cropMargins)
    }

    @Test
    fun `how a page is fitted is a choice remembered with the book`() = runTest {
        library.add(tenPages)
        val viewModel = reader(tenPages)

        viewModel.fit(PageFit.WIDTH)

        assertEquals(PageFit.WIDTH, (viewModel.state.value as ReaderState.Reading).layout.fit)
        assertEquals(PageFit.WIDTH, layouts.layouts[tenPages.id]?.fit)
    }

    @Test
    fun `going to a page shows it in the current view and remembers it`() = runTest {
        library.add(tenPages)
        val viewModel = reader(tenPages)
        viewModel.show(ViewMode.Spread(coverAlone = true))

        viewModel.goTo(PageIndex.ofPageNumber(7))

        assertEquals(listOf(6, 7), shown(viewModel))
        assertEquals(PageIndex.ofPageNumber(6), positions.pages[tenPages.id])
    }

    @Test
    fun `the bookmark button marks the first page on screen and pressing it again unmarks it`() = runTest {
        library.add(tenPages)
        val viewModel = reader(tenPages)
        viewModel.show(ViewMode.Spread(coverAlone = false))
        viewModel.goTo(PageIndex.ofPageNumber(5))
        assertEquals(false, (viewModel.state.value as ReaderState.Reading).bookmarked)

        viewModel.toggleBookmark()

        val marked = Bookmark(tenPages.id, BookmarkPlace.Page(PageIndex.ofPageNumber(5)), 42L)
        assertEquals(listOf(marked), bookmarks.all.value)
        assertEquals(true, (viewModel.state.value as ReaderState.Reading).bookmarked)

        viewModel.toggleBookmark()
        assertEquals(emptyList<Bookmark>(), bookmarks.all.value)
        assertEquals(false, (viewModel.state.value as ReaderState.Reading).bookmarked)
    }

    @Test
    fun `bookmarks are listed with the book and any of them can be removed`() = runTest {
        library.add(tenPages)
        val early = Bookmark(tenPages.id, BookmarkPlace.Page(PageIndex.ofPageNumber(2)), 1L)
        val late = Bookmark(tenPages.id, BookmarkPlace.Page(PageIndex.ofPageNumber(8)), 2L)
        bookmarks.add(late)
        bookmarks.add(early)
        val viewModel = reader(tenPages)
        assertEquals(listOf(early, late), (viewModel.state.value as ReaderState.Reading).bookmarks)

        viewModel.remove(early)

        assertEquals(listOf(late), (viewModel.state.value as ReaderState.Reading).bookmarks)
    }

    @Test
    fun `a book that is no longer in the library cannot be read`() = runTest {
        assertEquals(ReaderState.Missing, reader().state.value)

        reader().next()
        reader().show(ViewMode.SlidingSpread)
        reader().read(PageTurnDirection.RIGHT_TO_LEFT)
        reader().toggleBookmark()
        assertEquals(emptyList<Bookmark>(), bookmarks.all.value)
        assertEquals(emptyMap<BookId, ReadingLayout>(), layouts.layouts)
        assertEquals(emptyMap<BookId, PageIndex>(), positions.pages)
    }
}
