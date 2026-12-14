package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.common.PenSeen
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
            onExport = { },
            deskFor = { book, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(book.id, InMemoryJournal(), file, scope, InMemoryPens()).also { desk = it }
            },
        )
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        // Annotating begins with the pen in hand.
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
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

    private fun spreadTwoFingersAndHold() = page().performTouchInput {
        down(0, center - Offset(40f, 0f))
        down(1, center + Offset(40f, 0f))
        moveBy(0, Offset(-200f, 0f))
        moveBy(1, Offset(200f, 0f))
    }

    @Test
    fun twoFingersTheDeviceTakesBackAsItDoesAPalmLeaveThePageAsTheyFoundIt() {
        showWithThePenInHand()

        spreadTwoFingersAndHold()
        compose.waitForIdle()
        assertTrue("enlarged while they move: ${zoomPercent()}", zoomPercent() > 150)

        page().performTouchInput { cancel() }
        compose.waitForIdle()

        assertEquals("put back", 100, zoomPercent())
        assertEquals(0, drawn())
        assertEquals("1 / 5", indicator())
    }

    @Test
    fun whileReadingFingersTheDeviceTakesBackLeaveThePageAsTheyFoundItToo() {
        showWithThePenInHand()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        spreadTwoFingersAndHold()
        compose.waitForIdle()
        assertTrue("enlarged while they move: ${zoomPercent()}", zoomPercent() > 150)

        page().performTouchInput { cancel() }
        compose.waitForIdle()

        assertEquals("put back", 100, zoomPercent())
        assertEquals("and nothing is turned", "1 / 5", indicator())
    }

    @Test
    fun fingersMovingThePageTurnOutToBeAHandWhenThePenComesDownAmongThem() {
        val fingers = TwoFingers { 0L }
        fingers.begin()
        assertTrue(fingers.moveThePage(down = 2, pen = false))

        assertFalse("the pen has come: they move the page no further", fingers.moveThePage(down = 3, pen = true))
        assertTrue(fingers.wereAHand)
        assertFalse("nor after it has lifted", fingers.moveThePage(down = 2, pen = false))

        fingers.begin()
        assertFalse("a new touch starts clean", fingers.wereAHand)
    }

    @Test
    fun aPenHeldOverTheScreenAnywhereMakesFingersAHand() {
        var now = 10_000L
        val seen = PenSeen { now }
        val fingers = TwoFingers(seen) { now }
        fingers.begin()
        assertTrue("no pen was ever seen", fingers.moveThePage(down = 2, pen = false))

        seen.saw()
        now += 1_000
        fingers.begin()
        assertFalse(fingers.moveThePage(down = 2, pen = false))
        assertFalse("fingers that never moved the page were not taken back", fingers.wereAHand)

        now += 5_000
        fingers.begin()
        assertTrue("the pen has been away a while", fingers.moveThePage(down = 2, pen = false))
        val setBack = PenSeen { now }.also { it.saw() }
        now -= 100
        assertFalse("a clock set back is not a pen just seen", setBack.within(5_000))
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
