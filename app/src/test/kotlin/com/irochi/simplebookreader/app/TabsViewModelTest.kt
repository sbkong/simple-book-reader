package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.reader.OpenKeys
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.OpenTab
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.RememberedTabs
import com.irochi.simplebookreader.domain.library.TabMemory
import kotlinx.coroutines.CompletableDeferred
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
class TabsViewModelTest {
    private val library = InMemoryLibrary()
    private val pdf = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val epub = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 2L)

    /** Remembers the open books; reading them can be held back to see what happens meanwhile. */
    private class Memory(var kept: RememberedTabs = RememberedTabs()) : TabMemory {
        var reading = CompletableDeferred(Unit)
        val written = mutableListOf<RememberedTabs>()

        override suspend fun remembered(): RememberedTabs {
            reading.await()
            return kept
        }

        override suspend fun remember(tabs: RememberedTabs) {
            written += tabs
            kept = tabs
        }
    }

    private fun tabOf(book: Book) = OpenTab(book.id, book.format, book.title)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the first time no book is open`() = runTest {
        library.add(pdf)

        assertEquals(OpenTabs(), TabsViewModel(Memory(), library).tabs)
    }

    @Test
    fun `the books that were open come back under the library, the one that was on screen offered`() = runTest {
        library.add(pdf)
        library.add(epub)
        val memory = Memory(RememberedTabs(listOf(pdf.id, epub.id), current = pdf.id))

        val open = TabsViewModel(memory, library)

        assertEquals(OpenTabs(listOf(tabOf(pdf), tabOf(epub)), current = null), open.tabs)
        assertEquals(tabOf(pdf), open.offered)
    }

    @Test
    fun `going on with the book offered shows it and nothing is offered any more`() = runTest {
        library.add(pdf)
        library.add(epub)
        val open = TabsViewModel(Memory(RememberedTabs(listOf(pdf.id, epub.id), current = epub.id)), library)

        open.goOn()

        assertEquals(OpenTabs(listOf(tabOf(pdf), tabOf(epub)), epub.id), open.tabs)
        assertNull(open.offered)
    }

    @Test
    fun `staying at the library keeps the tabs, and the book is not offered the next time`() = runTest {
        library.add(pdf)
        val memory = Memory(RememberedTabs(listOf(pdf.id), current = pdf.id))
        val open = TabsViewModel(memory, library)

        open.stay()

        assertEquals(OpenTabs(listOf(tabOf(pdf)), current = null), open.tabs)
        assertNull(open.offered)
        assertNull(TabsViewModel(memory, library).offered, "the next time the app starts")
    }

    @Test
    fun `a book offered and not answered is offered again the next time`() = runTest {
        library.add(pdf)
        val memory = Memory(RememberedTabs(listOf(pdf.id), current = pdf.id))

        assertEquals(tabOf(pdf), TabsViewModel(memory, library).offered)

        assertEquals(RememberedTabs(listOf(pdf.id), current = pdf.id), memory.kept)
        assertEquals(tabOf(pdf), TabsViewModel(memory, library).offered)
    }

    @Test
    fun `opening another book instead answers what was offered`() = runTest {
        library.add(pdf)
        library.add(epub)
        val open = TabsViewModel(Memory(RememberedTabs(listOf(pdf.id), current = pdf.id)), library)

        shelfActions(open::alter, OpenKeys(), onAdd = {}).onOpen(epub)

        assertNull(open.offered)
        assertEquals(epub.id, open.tabs?.current)
    }

    @Test
    fun `where the library was on screen nothing is offered`() = runTest {
        library.add(pdf)

        val open = TabsViewModel(Memory(RememberedTabs(listOf(pdf.id), current = null)), library)

        assertEquals(OpenTabs(listOf(tabOf(pdf))), open.tabs)
        assertNull(open.offered)
    }

    @Test
    fun `a remembered book that is no longer in the library is left out`() = runTest {
        library.add(epub)
        val memory = Memory(RememberedTabs(listOf(pdf.id, epub.id), current = pdf.id))

        val open = TabsViewModel(memory, library)

        assertEquals(OpenTabs(listOf(tabOf(epub)), null), open.tabs)
        assertNull(open.offered, "the book that was being read is gone")
        assertEquals(RememberedTabs(listOf(epub.id)), memory.kept, "what is remembered loses the book too")
    }

    @Test
    fun `every change is remembered and the last one is what stays`() = runTest {
        library.add(pdf)
        library.add(epub)
        val memory = Memory()
        val viewModel = TabsViewModel(memory, library)

        viewModel.change(OpenTabs().opened(tabOf(pdf)))
        viewModel.change(OpenTabs().opened(tabOf(pdf)).opened(tabOf(epub)))
        viewModel.change(OpenTabs().opened(tabOf(pdf)).opened(tabOf(epub)).closed(pdf.id))

        assertEquals(RememberedTabs(listOf(epub.id), current = epub.id), memory.kept)
        val again = TabsViewModel(memory, library)
        assertEquals(memory.kept.among(listOf(pdf, epub)).library(), again.tabs)
        assertEquals(tabOf(epub), again.offered)
    }

    @Test
    fun `nothing is shown and nothing is written until what was open has been read`() = runTest {
        library.add(pdf)
        val memory = Memory(RememberedTabs(listOf(pdf.id), current = pdf.id))
        val held = CompletableDeferred<Unit>()
        val slow = object : TabMemory by memory {
            override suspend fun remembered(): RememberedTabs {
                held.await()
                return memory.kept
            }
        }

        val viewModel = TabsViewModel(slow, library)

        assertNull(viewModel.tabs)
        assertEquals(emptyList<RememberedTabs>(), memory.written)

        held.complete(Unit)

        assertEquals(OpenTabs(listOf(tabOf(pdf)), current = null), viewModel.tabs)
        assertEquals(tabOf(pdf), viewModel.offered)
    }

    @Test
    fun `two books deleted together both lose their tabs, and their passwords are forgotten`() = runTest {
        library.add(pdf)
        library.add(epub)
        val open = TabsViewModel(Memory(RememberedTabs(listOf(pdf.id, epub.id), current = null)), library)
        val keys = OpenKeys().apply { keep(pdf.id, "secret") }
        val shelf = shelfActions(open::alter, keys, onAdd = {})

        // The library tells of each deleted book in turn, before the screen has drawn the tabs anew.
        shelf.onDeleted(pdf)
        shelf.onDeleted(epub)

        assertEquals(OpenTabs(), open.tabs)
        assertNull(keys.of(pdf.id))
    }

    @Test
    fun `a book opened from the library gets a tab and is the one on screen`() = runTest {
        library.add(pdf)
        library.add(epub)
        val open = TabsViewModel(Memory(), library)
        val shelf = shelfActions(open::alter, OpenKeys(), onAdd = {})

        shelf.onOpen(pdf)
        shelf.onOpen(epub)

        assertEquals(OpenTabs(listOf(tabOf(pdf), tabOf(epub)), current = epub.id), open.tabs)
    }

    @Test
    fun `nothing is altered before what was open has been read`() = runTest {
        val memory = Memory().apply { reading = CompletableDeferred() }
        val open = TabsViewModel(memory, library)

        open.alter { it.opened(tabOf(pdf)) }

        assertNull(open.tabs)
    }
}
