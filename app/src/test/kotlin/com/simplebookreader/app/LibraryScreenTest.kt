package com.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.simplebookreader.app.library.LibraryScreen
import com.simplebookreader.app.library.LibraryTags
import com.simplebookreader.app.library.LibraryViewModel
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.BookProbe
import com.simplebookreader.domain.library.ImportBook
import com.simplebookreader.domain.library.ImportCandidate
import com.simplebookreader.domain.library.ImportStorage
import com.simplebookreader.domain.library.PageCount
import com.simplebookreader.domain.library.ProbeResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val covers = NoCovers()
    private var probeResult: ProbeResult = ProbeResult.Corrupted
    private val importBook = ImportBook(
        ImportStorage(library, InMemoryBookFiles(), covers),
        BookProbe { _, _ -> probeResult },
        { BookId("imported") },
        { 9L },
        setOf(BookFormat.PDF),
    )
    private val viewModel = LibraryViewModel(library, importBook)
    private var adds = 0
    private val opened = mutableListOf<Book>()

    private fun show() = compose.setContent {
        LibraryScreen(viewModel, covers, onAdd = { adds++ }, onOpen = { opened += it })
    }

    @Test
    fun anEmptyLibrarySaysSoAndOffersToAddABook() {
        show()

        compose.onNodeWithText(context.getString(R.string.library_empty)).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.ADD).performClick()
        assertEquals(1, adds)
    }

    @Test
    fun booksShowTheirTitleAndLengthAndOpenWhenTapped() {
        val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(373), 1L)
        runBlocking { library.add(book) }
        show()

        compose.onNodeWithText(context.getString(R.string.book_pages, 373)).assertIsDisplayed()
        compose.onNodeWithText("Deep Learning").assertIsDisplayed().performClick()

        assertEquals(listOf(book), opened)
    }

    @Test
    fun aRefusedImportExplainsWhy() {
        show()

        viewModel.import(ImportCandidate("broken.pdf", "content://1"))

        compose.onNodeWithText(context.getString(R.string.import_corrupted)).assertIsDisplayed()
    }

    @Test
    fun eachKindOfRefusalHasItsOwnWords() {
        show()

        viewModel.import(ImportCandidate("novel.epub", "content://2"))
        compose.onNodeWithText(context.getString(R.string.import_unsupported)).assertIsDisplayed()
    }
}
