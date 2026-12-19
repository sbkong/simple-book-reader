package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.LayoutDefault
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * A book with no layout of its own is laid out as the reader chose for all books, also while it
 * is open and that choice is changed. A book the reader laid out keeps its own.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookFollowsTheLayoutForAllTest {
    private val library = InMemoryLibrary()
    private val positions = InMemoryReadingPositions()
    private val layouts = InMemoryReadingLayouts()
    private val book = Book(BookId("b10"), "Ten", BookFormat.PDF, PageCount(10), addedAt = 2L)
    private val facing = ReadingLayout(
        ViewMode.Spread(coverAlone = true),
        PageTurnDirection.RIGHT_TO_LEFT,
        cropMargins = true,
        fit = PageFit.WIDTH,
    )

    /** The layout for all books, chosen while a book is open. */
    private class ForAll(first: ReadingLayout? = null) : LayoutDefault {
        val chosen = MutableStateFlow(first)

        override fun layout(): Flow<ReadingLayout?> = chosen

        override suspend fun save(layout: ReadingLayout) {
            chosen.value = layout
        }
    }

    private val forAll = ForAll()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun open(): ReaderViewModel {
        val storage = ReaderStorage(library, positions, layouts, InMemoryBookmarks(), defaults = forAll)
        return ReaderViewModel(book.id, storage)
    }

    private fun reading(viewModel: ReaderViewModel) = viewModel.state.value as ReaderState.Reading

    @Test
    fun `an open book with no layout of its own follows the one for all books and keeps none of it`() = runTest {
        library.add(book)
        positions.pages[book.id] = PageIndex.ofPageNumber(5)
        val viewModel = open()
        assertEquals(ReadingLayout.DEFAULT, reading(viewModel).layout)

        forAll.save(facing)

        assertEquals(facing, reading(viewModel).layout)
        assertEquals(listOf(4, 5), reading(viewModel).visible.map { it.pageNumber }, "the page read stays on screen")
        assertNull(layouts.layouts[book.id], "following is not having a layout of its own")

        forAll.save(ReadingLayout.DEFAULT)
        assertEquals(ReadingLayout.DEFAULT, reading(viewModel).layout, "and it goes on following")
    }

    @Test
    fun `once the reader lays the open book out it is the book's own and follows no longer`() = runTest {
        library.add(book)
        val viewModel = open()

        viewModel.cropMargins(true)
        forAll.save(facing)

        val own = ReadingLayout.DEFAULT.copy(cropMargins = true)
        assertEquals(own, reading(viewModel).layout)
        assertEquals(own, layouts.layouts[book.id])
    }

    @Test
    fun `a book that was kept a layout of its own does not follow`() = runTest {
        library.add(book)
        layouts.layouts[book.id] = ReadingLayout.DEFAULT
        val viewModel = open()

        forAll.save(facing)

        assertEquals(ReadingLayout.DEFAULT, reading(viewModel).layout)
    }

    @Test
    fun `a book taken back to the layout for all books has that as its own`() = runTest {
        library.add(book)
        forAll.save(facing)
        val viewModel = open()
        viewModel.show(ViewMode.Continuous)

        viewModel.lookLike(facing)

        assertEquals(facing, reading(viewModel).layout)
        assertEquals(facing, layouts.layouts[book.id])
        forAll.save(ReadingLayout.DEFAULT)
        assertEquals(facing, reading(viewModel).layout, "what was chosen for all books afterwards is not followed")
    }

    @Test
    fun `a book is laid out as another layout in one change, never half of it`() = runTest {
        library.add(book)
        val viewModel = open()
        val seen = mutableListOf<ReadingLayout>()
        val watching = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect { state -> (state as? ReaderState.Reading)?.let { seen += it.layout } }
        }

        viewModel.lookLike(facing)

        assertEquals(listOf(ReadingLayout.DEFAULT, facing), seen.distinct())
        watching.cancel()
    }

    @Test
    fun `a zoom locked for the book stays when it is laid out as another`() = runTest {
        library.add(book)
        val viewModel = open()
        val locked = Zoom(scale = 2f, panX = 0f, panY = 0f)
        viewModel.lock(locked)

        viewModel.lookLike(facing)

        assertEquals(facing.copy(lockedZoom = locked), reading(viewModel).layout)
    }
}
