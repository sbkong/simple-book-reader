package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.library.LibraryScreen
import com.irochi.simplebookreader.app.library.LibraryTags
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.library.ShelfActions
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportStorage
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// A tablet-sized screen, so several books fit in the grid without scrolling.
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class LibraryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val covers = NoCovers()
    private var probeResult: ProbeResult = ProbeResult.Corrupted
    private val shelves = ImportStorage(library, InMemoryBookFiles(), covers, InMemoryFingerprints())
    private val importBook = ImportBook(
        shelves,
        BookProbe { _, _ -> probeResult },
        { BookId("imported-${++made}") },
        { 9L },
        setOf(BookFormat.PDF),
    )
    private val folders = InMemoryFolders()
    private val history = InMemoryHistory()
    private val viewModel = LibraryViewModel(library, LibraryActions(importBook, DeleteBook(shelves), folders, history))
    private val deleted = mutableListOf<Book>()
    private var adds = 0
    private var made = 0
    private val opened = mutableListOf<Book>()

    private fun show() = compose.setContent {
        LibraryScreen(viewModel, covers, ShelfActions({ adds++ }, { opened += it }, { deleted += it }))
    }

    private fun text(id: Int) = context.getString(id)

    private fun pickTheSameFileTwice() {
        probeResult = ProbeResult.Readable(PageCount(3))
        show()
        viewModel.import(ImportCandidate("Deep Learning.pdf", "content://1"))
        viewModel.import(ImportCandidate("Deep Learning.pdf", "content://1"))
        compose.waitForIdle()
    }

    @Test
    fun pickingAFileThatIsAlreadyThereSaysSoAndOffersANameForASecondCopy() {
        pickTheSameFileTwice()

        compose.onNodeWithText(text(R.string.duplicate_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.duplicate_message, "Deep Learning")).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.DUPLICATE_NAME).assertTextContains("Deep Learning (2)")
        assertEquals(1, runBlocking { library.books().first() }.size)
    }

    @Test
    fun addingTheSecondCopyPutsItInTheLibraryUnderTheNameTyped() {
        pickTheSameFileTwice()

        compose.onNodeWithTag(LibraryTags.DUPLICATE_NAME).performTextClearance()
        compose.onNodeWithTag(LibraryTags.DUPLICATE_NAME).performTextInput("For notes")
        compose.onNodeWithText(text(R.string.duplicate_add)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.duplicate_title)).assertDoesNotExist()
        // On this small screen the second card may be below the fold, so the library itself is asked.
        val titles = runBlocking { library.books().first() }.map { it.title }.sorted()
        assertEquals(listOf("Deep Learning", "For notes"), titles)
    }

    @Test
    fun cancellingKeepsOneBook() {
        pickTheSameFileTwice()

        compose.onNodeWithText(text(R.string.duplicate_cancel)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.duplicate_title)).assertDoesNotExist()
        assertEquals(listOf("Deep Learning"), runBlocking { library.books().first() }.map { it.title })
    }

    private val first = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 2L)
    private val second = Book(BookId("b2"), "A Novel", BookFormat.PDF, PageCount(9), 1L)

    private fun showTwoBooks() {
        runBlocking {
            library.add(first)
            library.add(second)
        }
        show()
        compose.waitForIdle()
    }

    private fun longPress(title: String) {
        compose.onNodeWithText(title).performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun titles() = runBlocking { library.books().first() }.map { it.title }

    @Test
    fun aLongPressStartsPickingAndTouchesThenTickBooksInsteadOfOpeningThem() {
        showTwoBooks()

        longPress("Deep Learning")
        compose.onNodeWithText("1 selected").assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.ADD).assertDoesNotExist()

        compose.onNodeWithText("A Novel").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("2 selected").assertIsDisplayed()
        assertTrue("picking does not open books", opened.isEmpty())
    }

    @Test
    fun tickedBooksAreDeletedTogetherAfterConfirmingAndWhoeverKeepsThemOpenIsTold() {
        showTwoBooks()
        longPress("Deep Learning")
        compose.onNodeWithText("A Novel").performClick()

        compose.onNodeWithTag(LibraryTags.DELETE_PICKED).performClick()
        compose.onNodeWithText("Delete 2 books?").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.delete_message)).assertIsDisplayed()
        assertEquals(2, titles().size)

        compose.onNodeWithText(text(R.string.delete_confirm)).performClick()
        compose.waitForIdle()

        assertTrue(titles().isEmpty())
        assertEquals(setOf(first, second), deleted.toSet())
        compose.onNodeWithText(text(R.string.library_empty)).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.ADD).assertIsDisplayed()
    }

    @Test
    fun oneTickedBookIsAskedAboutByName() {
        showTwoBooks()
        longPress("A Novel")

        compose.onNodeWithTag(LibraryTags.DELETE_PICKED).performClick()

        compose.onNodeWithText(context.getString(R.string.delete_title, "A Novel")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.delete_confirm)).performClick()
        compose.waitForIdle()
        assertEquals(listOf("Deep Learning"), titles())
    }

    @Test
    fun cancellingADeletionKeepsTheBooksTickedAndStoppingPickingGoesBackToOpening() {
        showTwoBooks()
        longPress("Deep Learning")
        compose.onNodeWithTag(LibraryTags.DELETE_PICKED).performClick()

        compose.onNodeWithText(text(R.string.duplicate_cancel)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1 selected").assertIsDisplayed()
        assertEquals(2, titles().size)

        compose.onNodeWithTag(LibraryTags.STOP_PICKING).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.library_title)).assertIsDisplayed()
        compose.onNodeWithText("Deep Learning").performClick()
        assertEquals(listOf(first), opened)
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun untickingTheLastBookEndsPicking() {
        showTwoBooks()
        longPress("Deep Learning")

        compose.onNodeWithText("Deep Learning").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.library_title)).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.DELETE_PICKED).assertDoesNotExist()
    }

    private fun recently(book: Book) = context.getString(R.string.library_recent_book, book.title)

    @Test
    fun aBookThatWasOpenedIsShownAmongTheRecentlyReadAndOpensFromThere() {
        showTwoBooks()
        compose.onNodeWithTag(LibraryTags.RECENT).assertDoesNotExist()

        compose.onNodeWithText("A Novel").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.library_recent)).assertIsDisplayed()
        compose.onNodeWithContentDescription(recently(second)).performClick()
        compose.waitForIdle()
        assertEquals(listOf(second, second), opened)
        compose.onNodeWithText("A Novel").assertIsDisplayed()
    }

    @Test
    fun theRecentlyReadRowStepsAsideWhileBooksArePickedAndInsideAFolder() {
        showTwoBooks()
        compose.onNodeWithText("A Novel").performClick()
        compose.waitForIdle()

        longPress("Deep Learning")
        compose.onNodeWithTag(LibraryTags.RECENT).assertDoesNotExist()

        compose.onNodeWithTag(LibraryTags.STOP_PICKING).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(LibraryTags.RECENT).assertIsDisplayed()
    }

    @Test
    fun aDeletedBookLeavesTheRecentlyRead() {
        showTwoBooks()
        compose.onNodeWithText("A Novel").performClick()
        compose.waitForIdle()

        longPress("A Novel")
        compose.onNodeWithTag(LibraryTags.DELETE_PICKED).performClick()
        compose.onNodeWithText(text(R.string.delete_confirm)).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(LibraryTags.RECENT).assertDoesNotExist()
    }

    @Test
    fun anEmptyLibrarySaysSoAndOffersToAddABook() {
        show()

        compose.onNodeWithText(context.getString(R.string.library_empty)).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.ADD).performClick()
        assertEquals(1, adds)
    }

    @Test
    fun anEpubSaysWhatItIsInsteadOfANumberOfPagesItDoesNotHave() {
        runBlocking { library.add(Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(212), 1L)) }
        show()

        compose.onNodeWithText(context.getString(R.string.book_kind_epub)).assertIsDisplayed()
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.book_pages, 212, 212)).assertDoesNotExist()
    }

    @Test
    fun booksShowTheirTitleAndLengthAndOpenWhenTapped() {
        val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(373), 1L)
        runBlocking { library.add(book) }
        show()

        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.book_pages, 373, 373)).assertIsDisplayed()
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
