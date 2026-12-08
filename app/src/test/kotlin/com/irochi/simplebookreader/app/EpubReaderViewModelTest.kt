package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.epub.EpubReaderState
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EpubReaderViewModelTest {
    private val library = InMemoryLibrary()
    private val places = InMemoryEpubLocations()
    private val typography = InMemoryTypography()
    private val bookmarks = InMemoryBookmarks()
    private val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), addedAt = 1L)
    private val halfway = EpubLocation("{\"href\":\"c4.xhtml\"}", 0.5f)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun reader() =
        EpubReaderViewModel(book.id, EpubStorage(library, places, typography, bookmarks), now = { 42L })

    private fun reading(viewModel: EpubReaderViewModel) = viewModel.state.value as EpubReaderState.Reading

    @Test
    fun `a book never read opens at the beginning with the shared text setting`() = runTest {
        library.add(book)
        typography.current.value = EpubTypography(130, EpubFont.SERIF, LineSpacing.NORMAL)

        val state = reading(reader())

        assertEquals(book, state.book)
        assertNull(state.place)
        assertEquals(0, state.percent)
        assertEquals(EpubTypography(130, EpubFont.SERIF, LineSpacing.NORMAL), state.typography)
    }

    @Test
    fun `a book read before opens where the reader stopped`() = runTest {
        library.add(book)
        places.places[book.id] = halfway

        val state = reading(reader())

        assertEquals(halfway, state.place)
        assertEquals(50, state.percent)
    }

    @Test
    fun `moving through the book updates the progress and remembers the place`() = runTest {
        library.add(book)
        val viewModel = reader()

        viewModel.moved(halfway)

        assertEquals(50, reading(viewModel).percent)
        assertEquals(halfway, places.places[book.id])
        assertEquals(halfway, reading(viewModel).place, "reopening the book starts from here")
    }

    @Test
    fun `text choices change the shared setting`() = runTest {
        library.add(book)
        val viewModel = reader()

        viewModel.larger()
        viewModel.larger()
        viewModel.smaller()
        viewModel.use(EpubFont.SANS_SERIF)
        viewModel.use(LineSpacing.WIDE)

        val chosen = EpubTypography(110, EpubFont.SANS_SERIF, LineSpacing.WIDE)
        assertEquals(chosen, typography.current.value)
        assertEquals(chosen, reading(viewModel).typography)
    }

    @Test
    fun `the bookmark button marks the place being read and pressing it again unmarks it`() = runTest {
        library.add(book)
        val viewModel = reader()
        viewModel.toggleBookmark()
        assertEquals(emptyList<Bookmark>(), bookmarks.all.value, "nothing to mark before the book reports a place")

        viewModel.moved(halfway)
        viewModel.toggleBookmark()

        assertEquals(listOf(Bookmark(book.id, BookmarkPlace.Epub(halfway), 42L)), bookmarks.all.value)
        assertEquals(true, reading(viewModel).bookmarked)

        viewModel.toggleBookmark()
        assertEquals(emptyList<Bookmark>(), bookmarks.all.value)
        assertEquals(false, reading(viewModel).bookmarked)
    }

    @Test
    fun `a book that is no longer in the library cannot be read`() = runTest {
        val viewModel = reader()

        assertEquals(EpubReaderState.Missing, viewModel.state.value)
        viewModel.moved(halfway)
        assertEquals(emptyMap<BookId, EpubLocation>(), places.places)
    }
}
