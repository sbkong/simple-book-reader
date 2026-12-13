package com.irochi.simplebookreader.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.FloatingHandle
import com.irochi.simplebookreader.app.common.FloatingLine
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.app.reader.justCameTo
import com.irochi.simplebookreader.app.reader.lingerMillis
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The book's buttons, its bar and the tool box float over the page: whether they are out or put
 * away, the page stays where it is and as large as it is.
 */
@Config(qualifiers = "w800dp-h1200dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class FloatingBarsTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(12), 1L)
    private lateinit var viewModel: ReaderViewModel

    private fun show() {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { opened, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(opened.id, InMemoryJournal(), file, scope, InMemoryPens())
            },
        )
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun exists(tag: String) =
        compose.onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun pageBounds(page: Int = 0) =
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(page))).fetchSemanticsNode().boundsInRoot

    private fun tapMiddle() {
        compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { click(Offset(width / 2f, height / 2f)) }
        compose.waitForIdle()
    }

    @Test
    fun aBookOpensWithItsButtonsAndItsBarFloatingOverThePage() {
        show()

        compose.onNodeWithTag(BookTags.TOP_BAR).assertIsDisplayed()
        compose.onNodeWithTag(ReaderTags.PAGE_SLIDER).assertIsDisplayed()
        val page = pageBounds()
        val top = compose.onNodeWithTag(BookTags.TOP_BAR).fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag(ReaderTags.PAGE_SLIDER).fetchSemanticsNode().boundsInRoot
        assertTrue("the buttons lie over the page, not above it: $top over $page", top.bottom > page.top)
        assertTrue("the bar lies over the page, not below it: $bar over $page", bar.top < page.bottom)
    }

    @Test
    fun tappingTheMiddlePutsEverythingAwayAndBringsItBackAndThePageNeverMoves() {
        show()
        val with = pageBounds()

        tapMiddle()
        compose.mainClock.advanceTimeBy(LONG)
        assertFalse(exists(BookTags.TOP_BAR))
        assertFalse(exists(ReaderTags.PAGE_SLIDER))
        assertEquals("the page is where it was, as large as it was", with, pageBounds())

        tapMiddle()
        assertTrue(exists(BookTags.TOP_BAR))
        assertEquals(with, pageBounds())
    }

    @Test
    fun bringingTheToolBoxOutMovesNothingAndItLiesUnderTheButtons() {
        show()
        val before = pageBounds()

        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        assertEquals("the page is where it was", before, pageBounds())
        val buttons = compose.onNodeWithTag(BookTags.TOP_BAR).fetchSemanticsNode().boundsInRoot
        val box = compose.onNodeWithTag(AnnotateTags.TOOL_BOX).fetchSemanticsNode().boundsInRoot
        assertTrue("$box under $buttons", box.top >= buttons.bottom - 1f)
    }

    @Test
    fun withTheBarsAwayATurnOfThePageShowsWhereTheReaderIsForAMoment() {
        show()
        tapMiddle()
        compose.mainClock.autoAdvance = false
        assertFalse(exists(ReaderTags.PAGE_INDICATOR))

        compose.runOnUiThread { viewModel.next() }
        compose.mainClock.advanceTimeBy(300)
        assertTrue("the place shows after a turn", exists(ReaderTags.PAGE_INDICATOR))
        assertTrue(exists(ReaderTags.PAGE_SLIDER))
        assertFalse("the buttons stay away", exists(BookTags.TOP_BAR))

        compose.mainClock.advanceTimeBy(1_400)
        assertFalse("and is gone a second and a half after it", exists(ReaderTags.PAGE_INDICATOR))
    }

    @Test
    fun afterSeveralTurnsInARowThePlaceStaysLonger() {
        show()
        tapMiddle()
        compose.mainClock.autoAdvance = false

        compose.runOnUiThread { viewModel.next() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnUiThread { viewModel.next() }
        compose.mainClock.advanceTimeBy(1_800)
        assertTrue("still there where one turn would have let it go", exists(ReaderTags.PAGE_INDICATOR))

        compose.mainClock.advanceTimeBy(1_200)
        assertFalse(exists(ReaderTags.PAGE_INDICATOR))
    }

    @Test
    fun oneTurnLingersBrieflyAndSeveralLonger() {
        assertEquals(1_500L, lingerMillis(1))
        assertEquals(1_500L, lingerMillis(0))
        assertEquals(2_700L, lingerMillis(2))
        assertEquals(2_700L, lingerMillis(9))
    }

    @Test
    fun thePlaceABookOpensAtIsNotComeTo() {
        var place by mutableIntStateOf(3)
        var came by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent { came = justCameTo(place) }
        compose.mainClock.advanceTimeBy(100)
        assertFalse(came)

        place = 4
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        assertTrue(came)
        compose.mainClock.advanceTimeBy(1_600)
        assertFalse(came)
    }

    @Test
    fun theFloatingBarIsAThinLineWithARoundEndedHandle() {
        compose.setContent {
            Column(Modifier.width(200.dp).background(Color.White)) {
                Box(Modifier.testTag("handle")) { FloatingHandle() }
                Box(Modifier.testTag("line")) { FloatingLine() }
            }
        }
        fun dark(tag: String): Int {
            val drawn = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
            return (0 until drawn.height).sumOf { y ->
                (0 until drawn.width).count { x -> android.graphics.Color.red(drawn.getPixel(x, y)) < 160 }
            }
        }

        assertTrue("the handle's outline and its two strokes", dark("handle") > 60)
        assertTrue("the line runs the whole width", dark("line") > 150)
    }

    private companion object {
        const val LONG = 5_000L
    }
}
