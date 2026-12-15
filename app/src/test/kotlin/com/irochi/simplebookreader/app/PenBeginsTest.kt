package com.irochi.simplebookreader.app

import java.time.Duration
import org.robolectric.shadows.ShadowSystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.StateRestorationTester
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.reader.HandBesideThePen
import com.irochi.simplebookreader.app.reader.PenOnPage
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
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

/** A pen that touches a page being read begins annotating and draws; from then on fingers are left to read with. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PenBeginsTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val pens = InMemoryPens()
    private var desk: AnnotationDesk? = null
    private lateinit var screen: View
    private var clock = 0L

    private fun show(restoring: StateRestorationTester? = null) {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { opened, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(opened.id, InMemoryJournal(), file, scope, pens).also { desk = it }
            },
        )
        val content: @Composable () -> Unit = {
            screen = LocalView.current
            ReaderScreen(viewModel, tools, onClose = {})
        }
        if (restoring != null) restoring.setContent(content) else compose.setContent(content)
        compose.waitForIdle()
    }

    private fun state() = checkNotNull(desk).state.value

    private fun drawn() = state().drafts.pending

    private fun annotating() = compose.onAllNodes(androidx.compose.ui.test.hasTestTag(AnnotateTags.TOOL_BOX))
        .fetchSemanticsNodes().isNotEmpty()

    /** A spot on the first page, given as fractions of the page's picture, in the screen's pixels. */
    private fun onPage(x: Float, y: Float): Offset {
        val page = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).fetchSemanticsNode().boundsInRoot
        return Offset(page.left + page.width * x, page.top + page.height * y)
    }

    /** One touch that lands at [from], moves to [to] and lifts, each step [stepMillis] after the last. */
    private fun touch(from: Offset, to: Offset, toolType: Int, buttons: Int = 0, stepMillis: Long = 10) {
        val middle = Offset((from.x + to.x) / 2, (from.y + to.y) / 2)
        val steps = listOf(
            MotionEvent.ACTION_DOWN to from, MotionEvent.ACTION_MOVE to middle,
            MotionEvent.ACTION_MOVE to to, MotionEvent.ACTION_UP to to,
        )
        val began = clock
        compose.runOnUiThread {
            steps.forEach { (action, at) ->
                clock += stepMillis
                val held = if (action == MotionEvent.ACTION_UP) 0 else buttons
                screen.dispatchTouchEvent(event(began, action, at, toolType, held))
            }
        }
        compose.waitForIdle()
    }

    private fun event(began: Long, action: Int, at: Offset, toolType: Int, buttons: Int): MotionEvent {
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            this.toolType = toolType
        }
        val place = MotionEvent.PointerCoords().apply {
            x = at.x
            y = at.y
            pressure = 0.5f
            size = 0.1f
        }
        val finger = toolType == MotionEvent.TOOL_TYPE_FINGER
        val source = if (finger) InputDevice.SOURCE_TOUCHSCREEN else InputDevice.SOURCE_STYLUS
        return MotionEvent.obtain(
            began, clock, action, 1, arrayOf(pointer), arrayOf(place), 0, buttons, 1f, 1f, 0, 0, source, 0,
        )
    }

    private fun pen(from: Offset, to: Offset, buttons: Int = 0) = touch(from, to, MotionEvent.TOOL_TYPE_STYLUS, buttons)

    private fun finger(from: Offset, to: Offset) = touch(from, to, MotionEvent.TOOL_TYPE_FINGER)

    @Test
    fun aPenTouchingAPageBeingReadBeginsAnnotatingAndItsLineIsKept() {
        show()
        assertFalse(annotating())

        pen(onPage(0.3f, 0.4f), onPage(0.6f, 0.4f))

        assertTrue("the tool box is out", annotating())
        assertEquals(Tool.PEN, state().tool)
        val stroke = (drawn().single() as PageAnnotation.Ink).stroke
        assertEquals(PenKind.PEN, stroke.kind)
        assertEquals(0.3f, stroke.points.first().x, 0.02f)
        assertEquals(0.6f, stroke.points.last().x, 0.02f)
    }

    @Test
    fun aFingerOnAPageBeingReadBeginsNothing() {
        show()

        finger(onPage(0.45f, 0.4f), onPage(0.55f, 0.6f))

        assertFalse(annotating())
        assertEquals(Tool.NONE, state().tool)
        assertTrue(drawn().isEmpty())
    }

    @Test
    fun aPenWithItsButtonHeldOrItsEraserEndBeginsNothing() {
        show()

        pen(onPage(0.3f, 0.4f), onPage(0.6f, 0.4f), buttons = MotionEvent.BUTTON_STYLUS_PRIMARY)
        touch(onPage(0.3f, 0.5f), onPage(0.6f, 0.5f), MotionEvent.TOOL_TYPE_ERASER)

        assertFalse(annotating())
        assertTrue(drawn().isEmpty())
    }

    @Test
    fun whenTheReaderSwitchedItOffAPenBeginsNothing() {
        pens.kept.value = Pens(penStarts = false)
        show()

        pen(onPage(0.45f, 0.4f), onPage(0.55f, 0.6f))

        assertFalse(annotating())
        assertTrue(drawn().isEmpty())
    }

    @Test
    fun withOnlyThePenDrawingAFingerDrawsNothingAndTurnsThePage() {
        pens.kept.value = Pens(penOnly = true)
        show()
        pen(onPage(0.3f, 0.3f), onPage(0.6f, 0.3f))
        assertEquals(1, drawn().size)

        // The pen has been off the page a moment: a finger now is a finger, not the hand that holds it.
        clock += 2_000
        ShadowSystemClock.advanceBy(Duration.ofMillis(2_000))
        finger(onPage(0.8f, 0.5f), onPage(0.2f, 0.5f))
        compose.waitForIdle()
        assertEquals("the finger left no line", 1, drawn().size)
        val place = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).fetchSemanticsNode()
        assertEquals("and turned the page", "2 / 3", place.config[SemanticsProperties.Text].first().text)
        assertTrue("still annotating", annotating())
    }

    @Test
    fun whereFingersMayDrawTheyDoAlsoAfterThePenHasBegunAndStillWhenTheScreenIsMadeAnew() {
        val restoring = StateRestorationTester(compose)
        show(restoring)
        pen(onPage(0.3f, 0.3f), onPage(0.6f, 0.3f))
        clock += 6_000
        finger(onPage(0.3f, 0.5f), onPage(0.6f, 0.5f))
        assertEquals("the finger's line is kept as well", 2, drawn().size)

        // As on turning the tablet, or coming back after the app was put away.
        restoring.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertTrue("still annotating", annotating())
    }

    @Test
    fun annotatingBegunWithTheButtonLetsAFingerDrawAsBefore() {
        show()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        finger(onPage(0.3f, 0.5f), onPage(0.6f, 0.5f))

        assertEquals(1, drawn().size)
    }

    @Test
    fun aPenThatBeginsWithAToolThatDrawsNoLinesOnlyBringsTheToolBoxOut() {
        show()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.onNodeWithTag(AnnotateTags.tool(Tool.ERASER)).performScrollTo().performClick()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()
        assertFalse(annotating())

        pen(onPage(0.3f, 0.4f), onPage(0.6f, 0.4f))

        assertTrue(annotating())
        assertEquals(Tool.ERASER, state().tool)
        assertTrue(drawn().isEmpty())
    }

    @Test
    fun whereBeginningByTouchIsSwitchedOffInTheSettingsThePenBeginsNothing() {
        pens.kept.value = Pens().with(PenHabit.TOUCH_BEGINS, taken = false)
        show()

        pen(onPage(0.3f, 0.4f), onPage(0.6f, 0.4f))

        assertFalse(pens.kept.value.penStarts)
        assertFalse(annotating())
    }

    @Test
    fun aPenForWritingTurnsNothingAndNeitherDoesTheHandBesideItUntilThePenHasBeenAwayAWhile() {
        var now = 0L
        val beside = HandBesideThePen { now }

        assertFalse("a pen that is like a finger turns pages", beside.keepsOff(PointerType.Stylus, PenOnPage.TURNS))
        assertTrue(beside.keepsOff(PointerType.Stylus, PenOnPage.BEGINS))
        assertTrue(beside.keepsOff(PointerType.Eraser, PenOnPage.WRITES))

        now = 500
        assertTrue("a hand beside the pen", beside.keepsOff(PointerType.Touch, PenOnPage.WRITES))
        assertFalse("where the pen only begins, a finger reads", beside.keepsOff(PointerType.Touch, PenOnPage.BEGINS))
        now = 999
        assertTrue(beside.keepsOff(PointerType.Touch, PenOnPage.WRITES))
        now = 1_001
        assertFalse("the pen has been away", beside.keepsOff(PointerType.Touch, PenOnPage.WRITES))

        beside.seen(PointerType.Stylus)
        now = 1_500
        assertTrue("the pen was seen again", beside.keepsOff(PointerType.Touch, PenOnPage.WRITES))
        assertFalse(HandBesideThePen { now }.keepsOff(PointerType.Touch, PenOnPage.WRITES))
    }
}
