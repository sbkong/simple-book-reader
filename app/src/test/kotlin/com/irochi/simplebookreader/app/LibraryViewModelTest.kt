package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.library.DuplicateFound
import com.irochi.simplebookreader.app.library.ImportNotice
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.library.PasswordAsked
import com.irochi.simplebookreader.app.library.Picked
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportStorage
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val library = InMemoryLibrary()
    private var probeResult: ProbeResult = ProbeResult.Readable(PageCount(12))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private var made = 0
    private val folders = InMemoryFolders()
    private val history = InMemoryHistory()
    private var clock = 0L

    @Test
    fun `opening books puts them among the recently read, latest first`() = runTest {
        val viewModel = viewModel()
        val books = twoBooks(viewModel)
        val collecting = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.recent.collect {} }
        assertEquals(emptyList<Book>(), viewModel.recent.value)

        viewModel.opened(named(books, "Other"))
        viewModel.opened(named(books, "Deep Learning"))
        viewModel.opened(named(books, "Other"))

        assertEquals(listOf("Other", "Deep Learning"), viewModel.recent.value.map { it.title })
        collecting.cancel()
    }

    private suspend fun twoBooks(viewModel: LibraryViewModel): List<Book> {
        viewModel.import(ImportCandidate("Deep Learning.pdf", "content://1"))
        viewModel.import(ImportCandidate("Other.pdf", "content://2"))
        viewModel.import(ImportCandidate("Third.pdf", "content://3"))
        return library.books().first()
    }

    private fun named(books: List<Book>, title: String) = books.first { it.title == title }

    @Test
    fun `ticking a book starts picking and unticking the last one ends it`() = runTest {
        val viewModel = viewModel()
        val books = twoBooks(viewModel)
        val picking = viewModel.picking

        picking.toggle(named(books, "Deep Learning"))
        picking.toggle(named(books, "Other"))
        assertEquals(setOf(named(books, "Deep Learning").id, named(books, "Other").id), picking.state.value.ids)
        assertEquals(true, picking.state.value.picking)

        picking.toggle(named(books, "Deep Learning"))
        picking.toggle(named(books, "Other"))
        assertEquals(Picked(), picking.state.value)
        assertEquals(false, picking.state.value.picking)
    }

    @Test
    fun `the ticked books are deleted only after the reader confirms and whoever asked is told which`() = runTest {
        val viewModel = viewModel()
        val books = twoBooks(viewModel)
        val picking = viewModel.picking
        val told = mutableListOf<Book>()
        picking.toggle(named(books, "Deep Learning"))
        picking.toggle(named(books, "Third"))

        picking.askToDelete()
        assertEquals(true, picking.state.value.confirming)
        assertEquals(3, library.books().first().size)

        picking.confirmDelete(books) { told += it }

        assertEquals(Picked(), picking.state.value)
        assertEquals(listOf("Other"), library.books().first().map { it.title })
        assertEquals(setOf("Deep Learning", "Third"), told.map { it.title }.toSet())
    }

    @Test
    fun `every book can be ticked at once, keeping what was ticked before`() = runTest {
        val viewModel = viewModel()
        val books = twoBooks(viewModel)
        val picking = viewModel.picking
        picking.toggle(named(books, "Other"))

        picking.pickAll(books.filterNot { it.title == "Other" })

        assertEquals(books.map { it.id }.toSet(), picking.state.value.ids)
    }

    @Test
    fun `backing out of deleting keeps the books and keeps them ticked`() = runTest {
        val viewModel = viewModel()
        val books = twoBooks(viewModel)
        val picking = viewModel.picking
        picking.toggle(named(books, "Other"))

        picking.askToDelete()
        picking.cancelDelete()
        picking.confirmDelete(books) { error("the reader backed out") }

        assertEquals(Picked(setOf(named(books, "Other").id)), picking.state.value)
        assertEquals(3, library.books().first().size)
    }

    @Test
    fun `there is nothing to confirm with nothing ticked and stopping deletes nothing`() = runTest {
        val viewModel = viewModel()
        val books = twoBooks(viewModel)
        val picking = viewModel.picking

        picking.askToDelete()
        assertEquals(false, picking.state.value.confirming)

        picking.toggle(named(books, "Other"))
        picking.clear()
        picking.confirmDelete(books) { error("nothing was asked") }

        assertEquals(Picked(), picking.state.value)
        assertEquals(3, library.books().first().size)
    }

    @Test
    fun `picking a file that is already there asks before adding and adds nothing yet`() = runTest {
        val viewModel = viewModel()
        val picked = ImportCandidate("Deep Learning.pdf", "content://1")
        viewModel.import(picked)

        viewModel.import(picked)

        assertEquals(DuplicateFound(picked, "Deep Learning", "Deep Learning (2)"), viewModel.duplicate.value)
        assertEquals(listOf("Deep Learning"), library.books().first().map { it.title })
        assertNull(viewModel.notice.value)
    }

    @Test
    fun `the reader can add it once more under the name they type or under the suggested one`() = runTest {
        val viewModel = viewModel()
        val picked = ImportCandidate("Deep Learning.pdf", "content://1")
        viewModel.import(picked)

        viewModel.import(picked)
        viewModel.addDuplicateAs("  My second copy ")
        assertNull(viewModel.duplicate.value)

        viewModel.import(picked)
        viewModel.addDuplicateAs("   ")

        val titles = library.books().first().map { it.title }.sorted()
        assertEquals(listOf("Deep Learning", "Deep Learning (2)", "My second copy"), titles)
    }

    @Test
    fun `saying no leaves the library as it was and nothing more is asked`() = runTest {
        val viewModel = viewModel()
        val picked = ImportCandidate("Deep Learning.pdf", "content://1")
        viewModel.import(picked)
        viewModel.import(picked)

        viewModel.dismissDuplicate()
        viewModel.addDuplicateAs("too late")

        assertNull(viewModel.duplicate.value)
        assertEquals(listOf("Deep Learning"), library.books().first().map { it.title })
    }

    private fun viewModel(readableFiles: Boolean = true): LibraryViewModel {
        val probe = BookProbe { _, _ -> probeResult }
        val shelves = ImportStorage(library, InMemoryBookFiles(readableFiles), NoCovers(), InMemoryFingerprints())
        val importBook = ImportBook(
            shelves,
            probe,
            { BookId("b${++made}") },
            { 5L },
            setOf(BookFormat.PDF),
        )
        val actions = LibraryActions(importBook, DeleteBook(shelves), folders, history)
        return LibraryViewModel(library, actions, now = { ++clock })
    }

    @Test
    fun `an imported book appears in the library without a notice`() = runTest {
        val viewModel = viewModel()

        viewModel.import(ImportCandidate("Deep Learning.pdf", "content://1"))

        assertEquals(listOf("Deep Learning"), library.books().first().map { it.title })
        assertNull(viewModel.notice.value)
    }

    @Test
    fun `a corrupted file tells the reader and adds nothing`() = runTest {
        probeResult = ProbeResult.Corrupted
        val viewModel = viewModel()

        viewModel.import(ImportCandidate("broken.pdf", "content://2"))

        assertEquals(ImportNotice.CORRUPTED, viewModel.notice.value)
        assertEquals(emptyList<String>(), library.books().first().map { it.title })
    }

    @Test
    fun `a book locked by its seller tells the reader so and adds nothing`() = runTest {
        probeResult = ProbeResult.RightsProtected
        val viewModel = viewModel()

        viewModel.import(ImportCandidate("bought.pdf", "content://2"))

        assertEquals(ImportNotice.RIGHTS_PROTECTED, viewModel.notice.value)
        assertEquals(emptyList<String>(), library.books().first().map { it.title })
    }

    @Test
    fun `a picked file that cannot be read tells the reader`() = runTest {
        val viewModel = viewModel(readableFiles = false)

        viewModel.import(ImportCandidate("gone.pdf", "content://5"))

        assertEquals(ImportNotice.UNREADABLE, viewModel.notice.value)
    }

    @Test
    fun `each refusal has its own notice and a notice goes away once shown`() = runTest {
        val viewModel = viewModel()

        viewModel.import(ImportCandidate("novel.epub", "content://3"))
        assertEquals(ImportNotice.UNSUPPORTED, viewModel.notice.value)

        viewModel.noticeShown()
        assertNull(viewModel.notice.value)

        probeResult = ProbeResult.PasswordProtected
        viewModel.import(ImportCandidate("secret.pdf", "content://4"))
        assertNull(viewModel.notice.value, "a protected file is answered with a question, not a notice")
        val secret = ImportCandidate("secret.pdf", "content://4")
        assertEquals(PasswordAsked(secret, null, wrong = false), viewModel.password.value)
    }
}
