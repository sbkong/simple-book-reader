package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The bar of things to do with what is picked: it stays beside it while it is dragged, and what it offers. */
@RunWith(RobolectricTestRunner::class)
class SelectionBarFollowsTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "A book", BookFormat.PDF, PageCount(3), 1L)
    private val pens = InMemoryPens()
    private val page = PageIndex(0)
    private var desk: AnnotationDesk? = null

    private fun show() {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { book, file ->
                AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), pens)
                    .also { desk = it }
            },
        )
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()
    }

    private fun firstPage() = compose.onNodeWithTag(ReaderTags.pageImage(page))

    private fun bar() = compose.onNodeWithTag(AnnotateTags.SELECTION_BAR)

    private fun barPlace(): Offset = bar().fetchSemanticsNode().positionInRoot

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun state() = checkNotNull(desk).state.value

    /** Draws a level line across the middle of the first page and picks it with a frame dragged round it. */
    private fun pickALine() {
        val points = listOf(PagePoint(0.2f, 0.5f), PagePoint(0.4f, 0.5f))
        checkNotNull(desk).drew(PageAnnotation.Ink(page, Stroke(points, InkColor(-16777216), 0.004f, PenKind.PEN)))
        tap(AnnotateTags.tool(Tool.SELECT))
        firstPage().performTouchInput {
            swipe(Offset(width * 0.1f, height * 0.45f), Offset(width * 0.6f, height * 0.55f))
        }
        compose.waitForIdle()
    }

    @Test
    fun theBarGoesAlongWithWhatIsPickedWhileItIsDraggedAndDoesNotJumpWhenTheFingerLifts() {
        pens.kept.value = Pens(more = MoreTools(boxSelect = true))
        show()
        pickALine()
        val before = barPlace()

        firstPage().performTouchInput {
            down(Offset(width * 0.3f, height * 0.5f))
            moveTo(Offset(width * 0.3f, height * 0.6f))
            moveTo(Offset(width * 0.3f, height * 0.8f))
        }
        compose.waitForIdle()
        val during = barPlace()

        assertTrue("the bar went down with the line before the finger lifted: $during", during.y > before.y)
        firstPage().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals("and it is where it was when the finger lifts", during, barPlace())
    }

    @Test
    fun whatWasCopiedIsOfferedUntilTheReaderLetsGoOfItWithTheCrossShownOnlyBesideALonePaste() {
        pens.kept.value = Pens(more = MoreTools(boxSelect = true))
        show()
        pickALine()

        tap(AnnotateTags.COPY)
        compose.onNodeWithTag(AnnotateTags.PASTE).assertIsDisplayed()
        // While something is picked the bar goes when the selection goes: no cross is needed.
        compose.onNodeWithTag(AnnotateTags.PASTE_AWAY).assertDoesNotExist()

        checkNotNull(desk).selecting.clear()
        compose.waitForIdle()
        compose.onNodeWithTag(AnnotateTags.PASTE).assertIsDisplayed()
        tap(AnnotateTags.PASTE_AWAY)

        assertTrue(state().clipboard.isEmpty())
        bar().assertDoesNotExist()
        assertEquals("nothing was put down", 1, state().drafts.pending.size)
    }

    @Test
    fun turningThePageLetsGoOfWhatIsPicked() {
        pens.kept.value = Pens(more = MoreTools(boxSelect = true))
        show()
        pickALine()
        assertEquals(1, state().selection?.all?.size)
        assertTrue("the line just drawn can be taken back", state().drafts.canUndo)

        val next = ApplicationProvider.getApplicationContext<Context>().getString(R.string.annotate_next_page)
        compose.onNodeWithContentDescription(next).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("nothing is picked once the pages have changed", null, state().selection)
        bar().assertDoesNotExist()
        assertEquals("the line itself is kept", 1, state().drafts.pending.size)
        assertFalse("and there is no step to take back on pages no longer in front", state().drafts.canUndo)
        assertFalse(state().drafts.canRedo)
    }
}
