package com.irochi.simplebookreader.app

import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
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

/** With two pages side by side, a line carried from one page onto the other goes on there. */
@Config(qualifiers = "w1280dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class InkAcrossPagesTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val layouts = InMemoryReadingLayouts()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(4), 1L)
    private var desk: AnnotationDesk? = null
    private lateinit var screen: View
    private var clock = 0L
    private val left = PageIndex(0)
    private val right = PageIndex(1)

    private fun show() {
        runBlocking { library.add(book) }
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Spread(coverAlone = false), PageTurnDirection.LEFT_TO_RIGHT)
        val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks())
        val viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { opened, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(opened.id, InMemoryJournal(), file, scope, InMemoryPens()).also { desk = it }
            },
        )
        compose.setContent {
            screen = LocalView.current
            ReaderScreen(viewModel, tools, onClose = {})
        }
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()
    }

    private fun lines() = checkNotNull(desk).state.value.drafts.pending.map { it as PageAnnotation.Ink }

    /** A spot on a page, given as fractions of the page's picture, in the screen's pixels. */
    private fun on(page: PageIndex, x: Float, y: Float): Offset {
        val bounds = compose.onNodeWithTag(ReaderTags.pageImage(page)).fetchSemanticsNode().boundsInRoot
        return Offset(bounds.left + bounds.width * x, bounds.top + bounds.height * y)
    }

    /** A finger that lands on the first spot, passes through the others and lifts on the last. */
    private fun drag(vararg through: Pair<Float, Float>) {
        val began = clock
        compose.runOnUiThread {
            through.forEachIndexed { at, (x, y) ->
                clock += 10
                val action = if (at == 0) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE
                screen.dispatchTouchEvent(event(began, action, x, y))
            }
            clock += 10
            screen.dispatchTouchEvent(event(began, MotionEvent.ACTION_UP, through.last().first, through.last().second))
        }
        compose.waitForIdle()
    }

    private fun event(began: Long, action: Int, x: Float, y: Float): MotionEvent =
        MotionEvent.obtain(began, clock, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }

    private fun spot(at: Offset) = at.x to at.y

    /** A line across the left page, over the fold and on across the right page, all at one height. */
    private fun fromLeftOntoRight() = drag(
        spot(on(left, 0.5f, 0.4f)),
        spot(on(left, 0.8f, 0.4f)),
        spot(on(right, 0.3f, 0.4f)),
        spot(on(right, 0.6f, 0.4f)),
    )

    @Test
    fun aLineCarriedOntoTheNeighbouringPageGoesOnThereAndEndsAtTheEdgeOfThePageItBeganOn() {
        show()

        fromLeftOntoRight()

        val drawn = lines()
        assertEquals("one line on each page", listOf(left, right), drawn.map { it.page })
        val begun = drawn[0].stroke.points
        val carried = drawn[1].stroke.points
        assertEquals(0.5f, begun.first().x, 0.02f)
        assertEquals("it ends at the right edge of the left page", 1f, begun.last().x, 0.001f)
        assertEquals("and goes on from the left edge of the right page", 0f, carried.first().x, 0.001f)
        assertEquals(0.6f, carried.last().x, 0.02f)
        assertTrue("at the same height: ${carried.first().y}", kotlin.math.abs(carried.first().y - 0.4f) < 0.02f)
    }

    @Test
    fun undoTakesBackTheWholeLineOnBothPagesAtOnce() {
        show()
        fromLeftOntoRight()
        assertEquals(2, lines().size)

        compose.onNodeWithTag(AnnotateTags.UNDO).performClick()
        compose.waitForIdle()

        assertEquals(0, lines().size)
    }

    @Test
    fun aLineThatStaysOnItsPageIsOneLineOnThatPageAsBefore() {
        show()

        drag(spot(on(right, 0.2f, 0.3f)), spot(on(right, 0.5f, 0.5f)), spot(on(right, 0.7f, 0.6f)))

        assertEquals(listOf(right), lines().map { it.page })
    }

    @Test
    fun aLineBegunOnTheRightPageAndCarriedLeftGoesOnOnTheLeftPage() {
        show()

        drag(spot(on(right, 0.4f, 0.6f)), spot(on(right, 0.1f, 0.6f)), spot(on(left, 0.7f, 0.6f)))

        val drawn = lines()
        assertEquals(listOf(left, right), drawn.map { it.page }.sortedBy { it.value })
        val onLeft = drawn.first { it.page == left }.stroke.points
        assertEquals("it comes onto the left page at its right edge", 1f, onLeft.first().x, 0.001f)
        assertEquals(0.7f, onLeft.last().x, 0.02f)
    }
}
