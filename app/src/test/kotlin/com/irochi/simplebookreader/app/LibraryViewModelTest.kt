package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.library.DuplicateFound
import com.irochi.simplebookreader.app.library.ImportNotice
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.library.LibraryViewModel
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

    @Test
    fun `a book is deleted only after the reader confirms and whoever asked is told which`() = runTest {
        val viewModel = viewModel()
        viewModel.import(ImportCandidate("Deep Learning.pdf", "content://1"))
        viewModel.import(ImportCandidate("Other.pdf", "content://2"))
        val doomed = library.books().first().first { it.title == "Deep Learning" }
        val told = mutableListOf<Book>()

        viewModel.askToDelete(doomed)
        assertEquals(doomed, viewModel.deleting.value)
        assertEquals(2, library.books().first().size)

        viewModel.confirmDelete { told += it }

        assertNull(viewModel.deleting.value)
        assertEquals(listOf("Other"), library.books().first().map { it.title })
        assertEquals(listOf(doomed), told)
    }

    @Test
    fun `backing out deletes nothing and a stray confirmation does nothing`() = runTest {
        val viewModel = viewModel()
        viewModel.import(ImportCandidate("Deep Learning.pdf", "content://1"))
        val book = library.books().first().single()

        viewModel.askToDelete(book)
        viewModel.cancelDelete()
        viewModel.confirmDelete { error("nothing was asked") }

        assertNull(viewModel.deleting.value)
        assertEquals(listOf(book), library.books().first())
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
        return LibraryViewModel(library, LibraryActions(importBook, DeleteBook(shelves)))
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

        probeResult = ProbeResult.PasswordProtected
        viewModel.import(ImportCandidate("secret.pdf", "content://4"))
        assertEquals(ImportNotice.PASSWORD_PROTECTED, viewModel.notice.value)

        viewModel.noticeShown()
        assertNull(viewModel.notice.value)
    }
}
