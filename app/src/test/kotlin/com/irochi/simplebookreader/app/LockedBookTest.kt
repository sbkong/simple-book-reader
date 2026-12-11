package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.OpenKeys
import com.irochi.simplebookreader.app.reader.heightWhileDrawing
import com.irochi.simplebookreader.app.reader.roomFor
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.OpenTab
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A book added without removing its password asks for it before anything of the book is shown. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class LockedBookTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Contract", BookFormat.PDF, PageCount(3), 1L)
    private val pages = FakePages()
    private var desks = 0

    private fun open(password: String?) {
        pages.password = password
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val tools = ReaderTools(
            openPages = { pages },
            onExport = { },
            deskFor = { book, file ->
                desks++
                AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), InMemoryPens())
            },
        )
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun type(password: String) {
        compose.onNodeWithTag(ReaderTags.PASSWORD).performTextInput(password)
        compose.onNodeWithTag(ReaderTags.PASSWORD_OPEN).performClick()
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun anOrdinaryBookOpensStraightAway() {
        open(password = null)

        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertIsDisplayed()
        compose.onNodeWithTag(ReaderTags.PASSWORD).assertDoesNotExist()
    }

    @Test
    fun aBookKeptProtectedShowsNothingOfItselfUntilThePasswordIsTyped() {
        open(password = SECRET)

        compose.onNodeWithText(text(R.string.locked_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.locked_message)).assertIsDisplayed()
        compose.onNodeWithText("Contract").assertIsDisplayed()
        compose.onNodeWithTag(ReaderTags.PASSWORD_OPEN).assertIsNotEnabled()
        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertDoesNotExist()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).assertDoesNotExist()
        compose.onNodeWithTag(BookTags.CONTENTS).assertDoesNotExist()
        assertEquals("nothing is drawn or saved while it is shut", 0, pages.boxes.size + desks)
    }

    @Test
    fun aWrongPasswordSaysSoAndTheRightOneOpensTheBook() {
        open(password = SECRET)

        type("a guess")

        compose.onNodeWithText(text(R.string.password_wrong)).assertIsDisplayed()
        compose.onNodeWithTag(ReaderTags.PASSWORD_OPEN).assertIsNotEnabled()
        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertDoesNotExist()

        type(SECRET)

        compose.onNodeWithTag(ReaderTags.PASSWORD).assertDoesNotExist()
        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertIsDisplayed()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).assertIsDisplayed()
        assertEquals(listOf("a guess", SECRET), pages.tried)
        assertEquals("the password stays on the book unless asked", listOf(false, false), pages.forGood)
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()
    }

    @Test
    fun whileThePasswordIsBeingTriedTheScreenSaysSoAndTakesNoSecondTry() {
        open(password = SECRET)
        val slow = CompletableDeferred<Unit>()
        pages.unlocking = slow
        compose.onNodeWithTag(ReaderTags.PASSWORD_CHECKING).assertDoesNotExist()

        type(SECRET)

        compose.onNodeWithTag(ReaderTags.PASSWORD_CHECKING).assertIsDisplayed()
        compose.onNodeWithTag(ReaderTags.PASSWORD_OPEN).assertIsNotEnabled()

        slow.complete(Unit)
        compose.waitForIdle()

        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertIsDisplayed()
        assertEquals(listOf(SECRET), pages.tried)
    }

    @Test
    fun theKeyboardsOwnKeyOpensTheBookTooAndDoesNothingOnAnEmptyField() {
        open(password = SECRET)

        compose.onNodeWithTag(ReaderTags.PASSWORD).performImeAction()
        compose.waitForIdle()
        assertEquals("nothing typed, nothing tried", emptyList<String>(), pages.tried)

        compose.onNodeWithTag(ReaderTags.PASSWORD).performTextInput(SECRET)
        compose.onNodeWithTag(ReaderTags.PASSWORD).performImeAction()
        compose.waitForIdle()

        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertIsDisplayed()
        assertEquals(listOf(SECRET), pages.tried)
    }

    @Test
    fun theReaderCanHaveThePasswordTakenOffForGoodWhileOpeningTheBook() {
        open(password = SECRET)
        compose.onNodeWithTag(ReaderTags.PASSWORD_REMOVE).assertIsOff()
        compose.onNodeWithText(text(R.string.locked_remove)).assertIsDisplayed()

        compose.onNodeWithTag(ReaderTags.PASSWORD_REMOVE).performClick()
        compose.onNodeWithTag(ReaderTags.PASSWORD_REMOVE).assertIsOn()
        type(SECRET)

        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertIsDisplayed()
        assertEquals(listOf(true), pages.forGood)
    }

    @Test
    fun aPageNotYetDrawnIsGivenTheRoomItsOwnShapeNeeds() {
        val shapes = listOf(1.5f, 0.5f, 9f, 0f)

        val wide = roomFor(PageFit.WIDTH, PixelSize(1000, 800))

        assertEquals(1500, heightWhileDrawing(shapes, page = 0, box = wide))
        assertEquals("a wide page takes little room", 500, heightWhileDrawing(shapes, page = 1, box = wide))
        assertEquals("no taller than a page is ever drawn", 2000, heightWhileDrawing(shapes, page = 2, box = wide))
        assertEquals("a shape that makes no sense is ordinary paper", 1400, heightWhileDrawing(shapes, 3, wide))
        assertEquals("and so is a page the book did not tell about", 1400, heightWhileDrawing(shapes, 4, wide))
        assertEquals(1400, heightWhileDrawing(emptyList(), page = 0, box = wide))
    }

    @Test
    fun aPageFittedWholeIsGivenNoMoreRoomThanTheScreenIsTall() {
        val shapes = listOf(1.5f, 0.5f)
        val whole = roomFor(PageFit.WHOLE_PAGE, PixelSize(1000, 800))

        assertEquals(PixelSize(1000, 800), whole)
        assertEquals("a tall page is as tall as the screen", 800, heightWhileDrawing(shapes, page = 0, box = whole))
        assertEquals("a wide page is as wide as the screen", 500, heightWhileDrawing(shapes, page = 1, box = whole))
        assertEquals(PixelSize(1000, 2000), roomFor(PageFit.WIDTH, PixelSize(1000, 800)))
    }

    @Test
    fun nothingIsDrawnUntilTheAppIsReadyAndTheWatchingStopsOnceItIs() {
        val content = android.view.View(context)
        var ready = false
        var asked = 0
        holdFirstFrameUntil(content) {
            asked++
            ready
        }

        assertEquals("drawing is held back", true, content.viewTreeObserver.dispatchOnPreDraw())
        ready = true
        assertEquals("drawing goes ahead", false, content.viewTreeObserver.dispatchOnPreDraw())
        content.viewTreeObserver.dispatchOnPreDraw()
        assertEquals("it is not asked again once it has said yes", 2, asked)
    }

    @Test
    fun aPasswordIsRememberedOnlyWhileItsBookIsOpen() {
        val keys = OpenKeys()
        val other = BookId("b2")
        assertNull(keys.of(book.id))

        keys.keep(book.id, SECRET)
        keys.keep(other, "another")
        assertEquals(SECRET, keys.of(book.id))

        val tabs = OpenTabs()
            .opened(OpenTab(book.id, BookFormat.PDF, "Contract"))
            .opened(OpenTab(other, BookFormat.PDF, "B"))
        val left = tabs.closing(book.id, keys)

        assertNull("closing the book forgets its password", keys.of(book.id))
        assertEquals("another", keys.of(other))
        assertEquals(listOf(other), left.tabs.map { it.book })
    }

    private companion object {
        const val SECRET = "reader"
    }
}
