package com.irochi.simplebookreader.app

import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertTextEquals
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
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
import org.robolectric.annotation.GraphicsMode

/**
 * The panel of the pens has a sheet to try the pen on, and the touch on the page that shuts the
 * panel draws nothing in the book. The sheet is really drawn and its pixels looked at.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class TrialSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "A book", BookFormat.PDF, PageCount(3), 1L)
    private val pens = InMemoryPens()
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
        tap(AnnotateTags.TOGGLE)
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    /** Takes the tool and touches it once more, which opens its panel. */
    private fun openPanelOf(tool: Tool) {
        tap(AnnotateTags.tool(tool))
        if (!panelIsOpen()) tap(AnnotateTags.tool(tool))
    }

    private fun panelIsOpen() = compose.onAllNodesWithTag(AnnotateTags.SETTINGS).fetchSemanticsNodes().isNotEmpty()

    private fun sheet() = compose.onNodeWithTag(AnnotateTags.TRIAL_SHEET)

    private fun drawn() = checkNotNull(desk).state.value.drafts.pending

    private fun scribble() {
        sheet().performTouchInput { swipe(Offset(width * 0.2f, height * 0.5f), Offset(width * 0.8f, height * 0.5f)) }
        compose.waitForIdle()
    }

    /** How many of the sheet's pixels are not plain white paper. */
    private fun inked(): Int {
        val picture: Bitmap = sheet().captureToImage().asAndroidBitmap()
        return (0 until picture.width step 2).sumOf { x ->
            (0 until picture.height step 2).count { y -> picture.getPixel(x, y) != android.graphics.Color.WHITE }
        }
    }

    @Test
    fun aLineTriedOnTheSheetIsShownThereAndIsNotDrawnInTheBook() {
        show()
        openPanelOf(Tool.PEN)
        scribble()
        val withTheLine = inked()
        tap(AnnotateTags.TRIAL_CLEAR)
        val clean = inked()

        scribble()

        assertTrue("the line is on the sheet: $clean, $withTheLine", withTheLine != clean)
        assertEquals("tried again, it is there again", withTheLine, inked())
        assertTrue("and not in the book", drawn().isEmpty())
        compose.onNodeWithTag(AnnotateTags.SETTINGS).assertExists()
    }

    @Test
    fun theWordAtTheSheetsCornerClearsItAndSaysThatItDoes() {
        show()
        openPanelOf(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.TRIAL_CLEAR).assertDoesNotExist()
        val clean = inked()
        scribble()
        // A word, where there was a cross: a cross beside the panel's own was taken for shutting it.
        val word = ApplicationProvider.getApplicationContext<Context>().getString(R.string.trial_clear)
        compose.onNodeWithTag(AnnotateTags.TRIAL_CLEAR).assertTextEquals(word)

        tap(AnnotateTags.TRIAL_CLEAR)

        assertEquals(clean, inked())
        compose.onNodeWithTag(AnnotateTags.TRIAL_CLEAR).assertDoesNotExist()
    }

    @Test
    fun theHighlightersPanelHasASheetToo() {
        show()
        openPanelOf(Tool.HIGHLIGHTER)
        val clean = inked()

        scribble()

        assertTrue(inked() != clean)
        assertTrue(drawn().isEmpty())
    }

    @Test
    fun aMereTouchOnThePageThatShutsTheHighlightersPanelLeavesNoDotAndALineDrawnNextIsKept() {
        show()
        openPanelOf(Tool.HIGHLIGHTER)
        val page = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0)))

        // Low on the page, clear of the panel.
        page.performTouchInput { click(Offset(width * 0.2f, height * 0.9f)) }
        compose.waitForIdle()

        assertFalse("the panel is shut", panelIsOpen())
        assertTrue("and the touch that shut it left nothing: ${drawn()}", drawn().isEmpty())

        page.performTouchInput { swipe(Offset(width * 0.2f, height * 0.9f), Offset(width * 0.8f, height * 0.9f)) }
        compose.waitForIdle()
        assertEquals("the next line is drawn", 1, drawn().size)
    }

    @Test
    fun aLineDrawnWithTheTouchThatShutsThePanelIsNotDrawnEitherAndTheNextOneIs() {
        show()
        openPanelOf(Tool.HIGHLIGHTER)
        val page = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0)))

        page.performTouchInput { swipe(Offset(width * 0.2f, height * 0.9f), Offset(width * 0.8f, height * 0.9f)) }
        compose.waitForIdle()

        assertFalse("the touch shut the panel", panelIsOpen())
        assertTrue("and did nothing else, though it moved: ${drawn()}", drawn().isEmpty())
        compose.onNodeWithTag(AnnotateTags.KEPT_FROM_PAGE).assertDoesNotExist()

        page.performTouchInput { swipe(Offset(width * 0.2f, height * 0.9f), Offset(width * 0.8f, height * 0.9f)) }
        compose.waitForIdle()
        assertEquals(1, drawn().size)
    }

    @Test
    fun whileNoPanelIsOpenNothingLiesOverThePage() {
        show()
        tap(AnnotateTags.tool(Tool.HIGHLIGHTER))

        compose.onNodeWithTag(AnnotateTags.KEPT_FROM_PAGE).assertDoesNotExist()
    }

    @Test
    fun aMereTouchOnThePageThatShutsThePensPanelLeavesNoDot() {
        show()
        openPanelOf(Tool.PEN)
        val page = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0)))

        page.performTouchInput { click(Offset(width * 0.2f, height * 0.9f)) }
        compose.waitForIdle()

        assertFalse(panelIsOpen())
        assertTrue(drawn().isEmpty())
    }
}
