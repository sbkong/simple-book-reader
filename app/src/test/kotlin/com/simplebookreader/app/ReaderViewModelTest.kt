package com.simplebookreader.app

import com.simplebookreader.app.reader.ReaderState
import com.simplebookreader.app.reader.ReaderViewModel
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.PageCount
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
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), addedAt = 1L)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun reader() = ReaderViewModel(book.id, library, positions)

    private fun pageOf(viewModel: ReaderViewModel): PageIndex =
        (viewModel.state.value as ReaderState.Reading).page

    @Test
    fun `a book never read opens on its first page`() = runTest {
        library.add(book)

        assertEquals(ReaderState.Reading(book, PageIndex(0)), reader().state.value)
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
    fun `a book that is no longer in the library cannot be read`() = runTest {
        assertEquals(ReaderState.Missing, reader().state.value)

        reader().next()
        assertEquals(emptyMap<BookId, PageIndex>(), positions.pages)
    }
}
