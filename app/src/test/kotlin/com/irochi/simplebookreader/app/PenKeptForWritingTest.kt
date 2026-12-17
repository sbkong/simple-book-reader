package com.irochi.simplebookreader.app

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.common.AppTheme
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.ThemeChoice
import com.irochi.simplebookreader.app.common.ThemeMenu
import com.irochi.simplebookreader.app.epub.PagesFrame
import com.irochi.simplebookreader.app.reader.HandBesideThePen
import com.irochi.simplebookreader.app.reader.PenOnPage
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReaderTheme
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

/** A pen the reader keeps for writing turns no page, scrolls nothing and taps nothing; fingers read on. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PenKeptForWritingTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val layouts = InMemoryReadingLayouts()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(10), 1L)
    private val pens = InMemoryPens()
    private lateinit var viewModel: ReaderViewModel
    private var desk: AnnotationDesk? = null
    private lateinit var screen: View
    private var clock = 0L

    private fun show() {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks())
        viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { opened, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(opened.id, InMemoryJournal(), file, scope, pens).also { desk = it }
            },
        )
        compose.setContent {
            screen = LocalView.current
            ReaderScreen(viewModel, tools, onClose = {})
        }
        compose.waitForIdle()
    }

    private fun pageRead(): Int = (viewModel.state.value as ReaderState.Reading).page.value

    private fun annotating() = compose.onAllNodes(androidx.compose.ui.test.hasTestTag(AnnotateTags.TOOL_BOX))
        .fetchSemanticsNodes().isNotEmpty()

    /** A spot on the page area, given as fractions of it, in the screen's pixels. */
    private fun onPages(x: Float, y: Float): Offset {
        val area = compose.onNodeWithTag(ReaderTags.PAGE).fetchSemanticsNode().boundsInRoot
        return Offset(area.left + area.width * x, area.top + area.height * y)
    }

    /** One touch that lands at [from], moves to [to] in a few steps and lifts. */
    private fun touch(from: Offset, to: Offset, toolType: Int) {
        val began = clock
        val steps = 4
        compose.runOnUiThread {
            (0..steps).forEach { step ->
                clock += 10
                val at = from + (to - from) * (step / steps.toFloat())
                val action = if (step == 0) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE
                screen.dispatchTouchEvent(event(began, action, at, toolType))
            }
            clock += 10
            screen.dispatchTouchEvent(event(began, MotionEvent.ACTION_UP, to, toolType))
        }
        compose.waitForIdle()
    }

    private fun event(began: Long, action: Int, at: Offset, toolType: Int): MotionEvent {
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
        val pointers = arrayOf(pointer)
        return MotionEvent.obtain(began, clock, action, 1, pointers, arrayOf(place), 0, 0, 1f, 1f, 0, 0, source, 0)
    }

    private fun tap(at: Offset, toolType: Int) = touch(at, at, toolType)

    @Test
    fun aPenKeptForWritingTurnsNoPageByATapOrASwipeAndAFingerStillDoes() {
        pens.kept.value = Pens(penStarts = false, penTurns = false)
        show()

        tap(onPages(0.9f, 0.5f), MotionEvent.TOOL_TYPE_STYLUS)
        touch(onPages(0.7f, 0.5f), onPages(0.3f, 0.5f), MotionEvent.TOOL_TYPE_STYLUS)
        assertEquals("the pen turned nothing", 0, pageRead())
        assertFalse("and began nothing", annotating())

        tap(onPages(0.9f, 0.5f), MotionEvent.TOOL_TYPE_FINGER)
        assertEquals("a finger turns the page", 1, pageRead())
    }

    @Test
    fun aTapOfAPenKeptForWritingInTheMiddleLeavesTheButtonsWhereTheyAre() {
        pens.kept.value = Pens(penStarts = false, penTurns = false)
        show()

        tap(onPages(0.5f, 0.5f), MotionEvent.TOOL_TYPE_STYLUS)

        compose.onNodeWithTag(BookTags.TOP_BAR).assertExists()
    }

    @Test
    fun aPenThatIsNotKeptForWritingTurnsPagesAsAFingerDoes() {
        pens.kept.value = Pens(penStarts = false)
        show()

        tap(onPages(0.9f, 0.5f), MotionEvent.TOOL_TYPE_STYLUS)

        assertEquals(1, pageRead())
    }

    @Test
    fun aPenKeptForWritingStillBeginsAnnotatingWhereItsTouchDoesThat() {
        pens.kept.value = Pens(penTurns = false)
        show()

        touch(onPages(0.4f, 0.5f), onPages(0.6f, 0.5f), MotionEvent.TOOL_TYPE_STYLUS)

        assertTrue(annotating())
        assertEquals(0, pageRead())
    }

    @Test
    fun inOneLongColumnAPenKeptForWritingScrollsNothingAndAFingerScrolls() {
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)
        pens.kept.value = Pens(penStarts = false, penTurns = false)
        show()

        touch(onPages(0.5f, 0.9f), onPages(0.5f, 0.1f), MotionEvent.TOOL_TYPE_STYLUS)
        touch(onPages(0.5f, 0.9f), onPages(0.5f, 0.1f), MotionEvent.TOOL_TYPE_STYLUS)
        assertEquals("the pen scrolled nothing", 0, pageRead())

        touch(onPages(0.5f, 0.9f), onPages(0.5f, 0.1f), MotionEvent.TOOL_TYPE_FINGER)
        touch(onPages(0.5f, 0.9f), onPages(0.5f, 0.1f), MotionEvent.TOOL_TYPE_FINGER)
        assertTrue("a finger scrolls the column: ${pageRead()}", pageRead() > 0)
    }

    @Test
    fun inOneLongColumnAPenKeptForWritingStillDrawsOnceAToolIsInHand() {
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)
        pens.kept.value = Pens(penStarts = false, penTurns = false)
        show()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        touch(onPages(0.3f, 0.5f), onPages(0.6f, 0.5f), MotionEvent.TOOL_TYPE_STYLUS)

        assertEquals("the pen drew its line", 1, checkNotNull(desk).state.value.drafts.pending.size)
        assertEquals(0, pageRead())
    }

    @Test
    fun inOneLongColumnWhileOnlyThePenDrawsAFingerScrollsEvenWithAToolInHand() {
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)
        pens.kept.value = Pens(penOnly = true, penStarts = false)
        show()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        touch(onPages(0.5f, 0.9f), onPages(0.5f, 0.1f), MotionEvent.TOOL_TYPE_FINGER)
        touch(onPages(0.5f, 0.9f), onPages(0.5f, 0.1f), MotionEvent.TOOL_TYPE_FINGER)
        assertTrue("a finger scrolls the column while annotating: ${pageRead()}", pageRead() > 0)
        assertEquals("and draws nothing", 0, checkNotNull(desk).state.value.drafts.pending.size)

        touch(onPages(0.3f, 0.5f), onPages(0.6f, 0.5f), MotionEvent.TOOL_TYPE_STYLUS)
        assertEquals("the pen draws", 1, checkNotNull(desk).state.value.drafts.pending.size)
    }

    @Test
    fun inOneLongColumnAFingerThatDrawsScrollsNothing() {
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)
        pens.kept.value = Pens(penOnly = false, penStarts = false)
        show()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        touch(onPages(0.5f, 0.7f), onPages(0.5f, 0.3f), MotionEvent.TOOL_TYPE_FINGER)

        assertEquals("the finger drew a line", 1, checkNotNull(desk).state.value.drafts.pending.size)
        assertEquals("and the column stayed where it was", 0, pageRead())
    }

    /** The settings menu on its own, with the ways of the pen in it. */
    private fun showSettings() {
        compose.setContent {
            AppTheme(ThemeChoice(ReaderTheme.SYSTEM) {}) { WithPenChoice(pens) { ThemeMenu() } }
        }
    }

    private fun choose(habit: PenHabit) {
        compose.onNodeWithTag(BookTags.THEME).performClick()
        // The settings are a screen with a tab for each kind of setting.
        compose.onNodeWithTag(BookTags.settingsTab("pen")).performClick()
        compose.onNodeWithText(context.getString(habit.label)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun theSettingsKeepThePenForWritingAndLetItTurnAgain() {
        showSettings()

        choose(PenHabit.KEPT_FOR_WRITING)
        assertFalse(pens.kept.value.penTurns)

        choose(PenHabit.KEPT_FOR_WRITING)
        assertTrue(pens.kept.value.penTurns)
    }

    @Test
    fun everyWayOfThePenIsTakenUpAndDroppedInTheSettingsEachOnItsOwn() {
        showSettings()
        assertEquals("a pen's touch begins annotating at first", setOf(PenHabit.TOUCH_BEGINS), Pens().habits())

        choose(PenHabit.ONLY_THE_PEN_DRAWS)
        assertTrue(pens.kept.value.penOnly)
        choose(PenHabit.TOUCH_BEGINS)
        assertFalse(pens.kept.value.penStarts)
        choose(PenHabit.KEPT_FROM_GOING_BACK)
        assertFalse(pens.kept.value.penGoesBack)
        assertEquals(setOf(PenHabit.ONLY_THE_PEN_DRAWS, PenHabit.KEPT_FROM_GOING_BACK), pens.kept.value.habits())
        assertTrue("turning pages was left as it was", pens.kept.value.penTurns)

        PenHabit.entries.forEach { habit ->
            assertEquals(setOf(habit), Pens(penStarts = false).with(habit, taken = true).habits())
            assertTrue(Pens(penStarts = false).with(habit, taken = false).habits().isEmpty())
        }
    }

    @Test
    fun thePensPanelOffersNoneOfTheWaysOfThePen() {
        show()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN)).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(AnnotateTags.STRAIGHT).assertExists()
        PenHabit.entries.forEach { compose.onNodeWithText(context.getString(it.label)).assertDoesNotExist() }
    }

    @Test
    fun aPenThatRestsIsKeptOffAndTheHandThatReadsIsNot() {
        var now = 0L
        val beside = HandBesideThePen { now }

        assertTrue(beside.keepsOff(PointerType.Stylus, PenOnPage.RESTS))
        assertTrue(beside.keepsOff(PointerType.Eraser, PenOnPage.RESTS))
        now += 100
        assertFalse("a finger reads on at once", beside.keepsOff(PointerType.Touch, PenOnPage.RESTS))
    }

    private val asked = mutableListOf<PageAsk>()
    private val reached = mutableListOf<Int>()

    /** The frame an EPUB's pages lie in, over pages that take every touch that comes to them, as the engine's do. */
    private fun frame(penTurns: Boolean) = PagesFrame(context).apply {
        this.penTurns = penTurns
        onAsk = { asked += it }
        val pages = View(context).apply {
            setOnTouchListener { _, event ->
                reached += event.actionMasked
                true
            }
        }
        addView(pages)
        layout(0, 0, 800, 600)
        pages.layout(0, 0, 800, 600)
    }

    private fun PagesFrame.touched(action: Int, x: Float, afterMillis: Long, toolType: Int) {
        clock = afterMillis
        val event = event(0L, action, Offset(x, 300f), toolType)
        assertTrue(dispatchTouchEvent(event))
        event.recycle()
    }

    @Test
    fun inAnEpubATapOfAPenKeptForWritingNeverReachesThePagesAsATap() {
        val frame = frame(penTurns = false)

        frame.touched(MotionEvent.ACTION_DOWN, 700f, 10, MotionEvent.TOOL_TYPE_STYLUS)
        frame.touched(MotionEvent.ACTION_UP, 700f, 60, MotionEvent.TOOL_TYPE_STYLUS)

        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), reached)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun inAnEpubADragOfAPenKeptForWritingPullsNoPage() {
        val frame = frame(penTurns = false)

        frame.touched(MotionEvent.ACTION_DOWN, 700f, 10, MotionEvent.TOOL_TYPE_STYLUS)
        frame.touched(MotionEvent.ACTION_MOVE, 500f, 30, MotionEvent.TOOL_TYPE_STYLUS)
        frame.touched(MotionEvent.ACTION_MOVE, 300f, 50, MotionEvent.TOOL_TYPE_STYLUS)
        frame.touched(MotionEvent.ACTION_UP, 300f, 70, MotionEvent.TOOL_TYPE_STYLUS)

        assertTrue("nothing was asked of the pages: $asked", asked.isEmpty())
        assertFalse("and the pages never saw the pen lift", MotionEvent.ACTION_UP in reached)
    }

    @Test
    fun inAnEpubAPenKeptForWritingThatRestsFirstIsLeftToThePagesToChooseWordsWith() {
        val frame = frame(penTurns = false)

        frame.touched(MotionEvent.ACTION_DOWN, 400f, 10, MotionEvent.TOOL_TYPE_STYLUS)
        frame.touched(MotionEvent.ACTION_UP, 400f, 2_000, MotionEvent.TOOL_TYPE_STYLUS)

        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), reached)
    }

    @Test
    fun inAnEpubAPenThatTurnsAndAFingerAreAsTheyWere() {
        val turning = frame(penTurns = true)
        turning.touched(MotionEvent.ACTION_DOWN, 700f, 10, MotionEvent.TOOL_TYPE_STYLUS)
        turning.touched(MotionEvent.ACTION_UP, 700f, 60, MotionEvent.TOOL_TYPE_STYLUS)
        assertEquals("a pen that turns taps", listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), reached)

        reached.clear()
        val kept = frame(penTurns = false)
        kept.touched(MotionEvent.ACTION_DOWN, 700f, 110, MotionEvent.TOOL_TYPE_FINGER)
        kept.touched(MotionEvent.ACTION_MOVE, 400f, 130, MotionEvent.TOOL_TYPE_FINGER)
        kept.touched(MotionEvent.ACTION_UP, 400f, 150, MotionEvent.TOOL_TYPE_FINGER)
        assertTrue("a finger pulls the pages whatever the pen is kept for: $asked", asked.isNotEmpty())
    }
}
