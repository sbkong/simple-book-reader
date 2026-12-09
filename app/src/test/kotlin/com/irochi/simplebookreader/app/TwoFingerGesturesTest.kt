package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.app.reader.TwoFingers
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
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

/** With a tool in hand one finger draws and two fingers move the page. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class TwoFingerGesturesTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(5), 1L)
    private var desk: AnnotationDesk? = null

    private fun showWithThePenInHand() {
        runBlocking { library.add(book) }
        val layouts = InMemoryReadingLayouts()
        layouts.layouts[book.id] = ReadingLayout.DEFAULT.copy(mode = ViewMode.SinglePage)
        val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks())
        val viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { _, _ -> },
            deskFor = { book, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(book.id, InMemoryJournal(), file, scope, InMemoryPens()).also { desk = it }
            },
        )
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN)).performClick()
        compose.waitForIdle()
    }

    private fun page() = compose.onNodeWithTag(ReaderTags.PAGE)

    private fun zoomPercent(): Int =
        page().fetchSemanticsNode().config[SemanticsProperties.StateDescription].removeSuffix("%").toInt()

    private fun indicator(): String {
        val label = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).fetchSemanticsNode()
        return label.config[SemanticsProperties.Text].first().text
    }

    private fun drawn() = checkNotNull(desk).state.value.drafts.pending.size

    @Test
    fun oneFingerStillDraws() {
        showWithThePenInHand()

        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(1, drawn())
        assertEquals(100, zoomPercent())
        assertEquals("1 / 5", indicator())
    }

    @Test
    fun twoFingersPinchingZoomThePageAndDrawNothing() {
        showWithThePenInHand()

        page().performTouchInput {
            pinch(
                start0 = center - Offset(40f, 0f),
                end0 = center - Offset(240f, 0f),
                start1 = center + Offset(40f, 0f),
                end1 = center + Offset(240f, 0f),
            )
        }
        compose.waitForIdle()

        assertTrue("zoomed in: ${zoomPercent()}", zoomPercent() > 150)
        assertEquals("the line the first finger began is dropped", 0, drawn())
        assertTrue("and no line is left half drawn", checkNotNull(desk).state.value.drafts.pending.isEmpty())
    }

    @Test
    fun twoFingersSwipingTogetherTurnThePageAndDrawNothing() {
        showWithThePenInHand()

        page().performTouchInput {
            pinch(
                start0 = center + Offset(200f, -60f),
                end0 = center + Offset(-200f, -60f),
                start1 = center + Offset(200f, 60f),
                end1 = center + Offset(-200f, 60f),
            )
        }
        compose.waitForIdle()

        assertEquals("2 / 5", indicator())
        assertEquals(0, drawn())
    }

    @Test
    fun fingersBesideAPenAreAHandAndDoNotMoveThePage() {
        var clock = 1_000L
        val fingers = TwoFingers(now = { clock })

        fingers.begin()
        assertFalse("one finger draws", fingers.moveThePage(down = 1, pen = false))
        assertTrue("the second finger makes it a move", fingers.moveThePage(down = 2, pen = false))
        assertTrue("and it stays one when a finger lifts first", fingers.moveThePage(down = 1, pen = false))
        assertTrue(fingers.took)

        fingers.begin()
        assertFalse(fingers.took)
        assertFalse("a pen and a finger", fingers.moveThePage(down = 2, pen = true))
        assertFalse("the hand shifts while the pen is still down", fingers.moveThePage(down = 3, pen = true))

        clock += 2_000
        fingers.begin()
        assertFalse("two fingers just after the pen lifted", fingers.moveThePage(down = 2, pen = false))

        clock += 5_000
        fingers.begin()
        assertTrue("later they move the page again", fingers.moveThePage(down = 2, pen = false))
    }
}
