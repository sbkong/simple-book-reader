package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.library.ImportNotice
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.BookFormat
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

    private fun viewModel(readableFiles: Boolean = true): LibraryViewModel {
        val probe = BookProbe { _, _ -> probeResult }
        val importBook = ImportBook(
            ImportStorage(library, InMemoryBookFiles(readableFiles), NoCovers()),
            probe,
            { BookId("b1") },
            { 5L },
            setOf(BookFormat.PDF),
        )
        return LibraryViewModel(library, importBook)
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
