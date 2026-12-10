package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.reader.PageChanges
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Putting a blank page into the book on screen, turning a page and taking one out. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PageEditingScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val layouts = InMemoryReadingLayouts()
    private val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks())
    private var book = Book(BookId("b1"), "Notes", BookFormat.PDF, PageCount(3), 1L)
    private val edits = mutableListOf<PageEdit>()
    private var opened = 0

    /** What the app answers a change with; the engine that makes it only runs on a device. */
    private var answer: suspend (Book, PageEdit) -> Book? = { book, edit ->
        book.copy(pageCount = edit.countAfter(book.pageCount))
    }
    private val tools = ReaderTools(
        openPages = {
            opened++
            FakePages()
        },
        onExport = { },
        deskFor = { book, file ->
            AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), InMemoryPens())
        },
        pageChanges = PageChanges(
            make = { book, edit ->
                edits += edit
                before = book
                answer(book, edit)
            },
            takeBack = { before.also { before = null } },
            canTakeBack = { before != null },
        ),
    )

    /** The book as it was before the last change, for as long as that can be taken back. */
    private var before: Book? = null

    private fun show() {
        runBlocking { library.add(book) }
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    private fun askToEdit() {
        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
        compose.onNodeWithText(text(R.string.page_edit)).performClick()
        compose.waitForIdle()
    }

    private fun press(label: Int) {
        compose.onNodeWithText(text(label)).performClick()
        compose.waitForIdle()
    }

    private fun indicator() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    @Test
    fun aBlankPagePutInBehindThePageOnScreenIsShownAndTheBookIsOpenedAnew() {
        show()
        assertEquals(1, opened)

        askToEdit()
        compose.onNodeWithTag(ReaderTags.PAGE_EDIT).assertIsDisplayed()
        press(R.string.page_edit_blank_after)

        assertEquals(listOf<PageEdit>(PageEdit.AddBlank(PageIndex(0), after = true)), edits)
        compose.onNodeWithTag(ReaderTags.PAGE_EDIT).assertDoesNotExist()
        indicator().assertTextEquals("2 / 4")
        assertEquals("the changed file is opened afresh", 2, opened)
    }

    @Test
    fun aBlankPageBeforeAndTurningEitherWayAreAskedForThePageOnScreen() {
        show()

        askToEdit()
        press(R.string.page_edit_blank_before)
        indicator().assertTextEquals("1 / 4")
        askToEdit()
        press(R.string.page_edit_turn_left)
        askToEdit()
        press(R.string.page_edit_turn_right)

        val first = PageIndex(0)
        val asked = listOf(
            PageEdit.AddBlank(first, after = false),
            PageEdit.Rotate(first, clockwise = false),
            PageEdit.Rotate(first, clockwise = true),
        )
        assertEquals(asked, edits)
        indicator().assertTextEquals("1 / 4")
    }

    @Test
    fun takingAPageOutIsAskedAboutOnceMoreAndCanBeCalledOff() {
        show()
        askToEdit()

        press(R.string.page_edit_remove)
        compose.onNodeWithText(context.getString(R.string.page_edit_remove_title, 1)).assertIsDisplayed()
        press(R.string.page_edit_remove_cancel)
        assertTrue(edits.isEmpty())
        compose.onNodeWithTag(ReaderTags.PAGE_EDIT).assertIsDisplayed()

        press(R.string.page_edit_remove)
        press(R.string.page_edit_remove_confirm)

        assertEquals(listOf<PageEdit>(PageEdit.Remove(PageIndex(0))), edits)
        indicator().assertTextEquals("1 / 2")
    }

    @Test
    fun theOnlyPageOfABookCannotBeTakenOut() {
        book = book.copy(pageCount = PageCount(1))
        show()

        askToEdit()

        compose.onNodeWithText(text(R.string.page_edit_remove)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.page_edit_turn_right)).assertIsEnabled()
    }

    @Test
    fun withTwoPagesOnScreenTheReaderSaysWhichOneIsMeant() {
        val facing = ReadingLayout(ViewMode.Spread(coverAlone = false), PageTurnDirection.LEFT_TO_RIGHT)
        runBlocking { layouts.save(book.id, facing) }
        show()

        askToEdit()
        compose.onNodeWithTag(ReaderTags.pageToEdit(PageIndex(1))).performClick()
        press(R.string.page_edit_turn_right)

        assertEquals(listOf<PageEdit>(PageEdit.Rotate(PageIndex(1), clockwise = true)), edits)
    }

    @Test
    fun whileAChangeIsBeingMadeNothingElseCanBeAskedAndAFailureIsSaid() {
        val done = CompletableDeferred<Book?>()
        answer = { _, _ -> done.await() }
        show()
        askToEdit()

        press(R.string.page_edit_turn_right)

        compose.onNodeWithTag(ReaderTags.PAGE_EDIT_WORKING).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.page_edit_blank_after)).assertIsNotEnabled()

        done.complete(null)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.page_edit_failed)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.page_edit_blank_after)).assertIsEnabled()
        indicator().assertTextEquals("1 / 3")

        press(R.string.page_edit_close)
        compose.onNodeWithTag(ReaderTags.PAGE_EDIT).assertDoesNotExist()
    }

    @Test
    fun theLastChangeCanBeTakenBackFromTheSameWindowAndOnlyOnce() {
        show()
        askToEdit()
        compose.onNodeWithText(text(R.string.page_edit_take_back)).assertDoesNotExist()

        press(R.string.page_edit_blank_after)
        indicator().assertTextEquals("2 / 4")
        askToEdit()
        press(R.string.page_edit_take_back)

        indicator().assertTextEquals("2 / 3")
        assertEquals("the file is opened afresh each time it changes", 3, opened)
        askToEdit()
        compose.onNodeWithText(text(R.string.page_edit_take_back)).assertDoesNotExist()
    }
}
