package com.irochi.simplebookreader.app

import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.pagesTurned
import com.irochi.simplebookreader.app.annotate.unpickAcross
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Loop
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * With the selection tool in hand, a pen with its side button held takes away from what is picked
 * whatever it loops round, and rubs nothing out. Turning to other pages lets go of what is picked
 * and of the steps taken.
 */
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class TakingAwayFromWhatIsPickedTest {
    @get:Rule
    val compose = createComposeRule()

    private val page = PageIndex(0)
    private val next = PageIndex(1)
    private val pens = InMemoryPens().apply { kept.value = Pens(more = MoreTools(boxSelect = true)) }
    private val desk = AnnotationDesk(
        BookId("b1"), InMemoryJournal(), FakeAnnotationFile(), CoroutineScope(Dispatchers.Unconfined), pens,
    )
    private val erased = mutableListOf<PagePoint>()
    private val actions = object : InkActions {
        override fun drew(annotation: PageAnnotation) = Unit

        override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) {
            erased += at
        }

        override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit

        override fun askNote(page: PageIndex, at: PagePoint) = Unit
    }
    private lateinit var screen: View

    private fun line(y: Float, on: PageIndex = page) = PageAnnotation.Ink(
        on,
        Stroke(listOf(PagePoint(0.3f, y), PagePoint(0.6f, y)), InkColor(-16777216), 0.004f, PenKind.PEN),
    )

    private val upper = line(0.3f)
    private val lower = line(0.7f)

    private fun picked() = desk.state.value.selection

    private fun show() {
        compose.setContent {
            screen = LocalView.current
            val state by desk.state.collectAsState()
            Box(Modifier.size(SIDE.dp)) {
                val ink = InkLayer(state, actions, selecting = desk.selecting)
                PageInk(page, ContentBounds.WHOLE_PAGE, ink, Modifier.size(SIDE.dp))
            }
        }
        compose.waitForIdle()
    }

    private fun drawBothAndPickThem() {
        desk.drew(upper)
        desk.drew(lower)
        desk.pick(Tool.SELECT)
        desk.selecting.selectAll(listOf(page))
        compose.waitForIdle()
        assertEquals(2, picked()?.all?.size)
    }

    /** A pen dragged from one corner of a frame to the other, with [buttons] held until it lifts. */
    private fun penFrame(from: Pair<Float, Float>, to: Pair<Float, Float>, buttons: Int) {
        val steps = listOf(
            MotionEvent.ACTION_DOWN to from,
            MotionEvent.ACTION_MOVE to ((from.first + to.first) / 2 to (from.second + to.second) / 2),
            MotionEvent.ACTION_MOVE to to,
            MotionEvent.ACTION_UP to to,
        )
        compose.runOnUiThread {
            steps.forEachIndexed { at, (action, spot) ->
                val held = if (action == MotionEvent.ACTION_UP) 0 else buttons
                screen.dispatchTouchEvent(penEvent(action, spot, at, held))
            }
        }
        compose.waitForIdle()
    }

    private fun penEvent(action: Int, spot: Pair<Float, Float>, step: Int, buttons: Int): MotionEvent {
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_STYLUS
        }
        val place = MotionEvent.PointerCoords().apply {
            x = spot.first * SIDE
            y = spot.second * SIDE
            pressure = 0.5f
            size = 0.1f
        }
        return MotionEvent.obtain(
            0L, step * STEP_MILLIS, action, 1, arrayOf(pointer), arrayOf(place), 0, buttons, 1f, 1f, 0, 0,
            InputDevice.SOURCE_STYLUS, 0,
        )
    }

    @Test
    fun aPenWithItsButtonHeldTakesAwayWhatItFramesAndTheRestStaysPicked() {
        show()
        drawBothAndPickThem()

        penFrame(0.1f to 0.15f, 0.9f to 0.45f, MotionEvent.BUTTON_STYLUS_PRIMARY)

        assertEquals("only the lower line is still picked", listOf<PageAnnotation>(lower), picked()?.all)
        assertEquals("nothing was rubbed out", 2, desk.state.value.drafts.pending.size)
        assertTrue("the button does not rub out with the selection tool in hand: $erased", erased.isEmpty())
    }

    @Test
    fun aPenWithItsButtonHeldDoesNotMoveWhatIsPickedEvenWhereItStartsInsideTheFrame() {
        show()
        drawBothAndPickThem()

        // From between the two lines, inside the frame round both, down past the lower one.
        penFrame(0.2f to 0.5f, 0.8f to 0.9f, MotionEvent.BUTTON_STYLUS_PRIMARY)

        assertEquals(listOf<PageAnnotation>(upper), picked()?.all)
        val drawn = desk.state.value.drafts.pending
        assertEquals("the lines are where they were", listOf<PageAnnotation>(upper, lower), drawn)
    }

    @Test
    fun withoutTheButtonThePenPicksAnewAsBefore() {
        show()
        drawBothAndPickThem()

        penFrame(0.1f to 0.15f, 0.9f to 0.45f, 0)

        assertEquals(listOf<PageAnnotation>(upper), picked()?.all)
    }

    @Test
    fun takingEverythingAwayLeavesNothingPickedAndTakingAwayFromNothingDoesNothing() {
        drawBothAndPickThem()
        val round = Loop.box(PagePoint(0.1f, 0.1f), PagePoint(0.9f, 0.9f))

        desk.selecting.unpickAcross(listOf(page to round))
        assertNull(picked())

        desk.selecting.unpickAcross(listOf(page to round))
        assertNull(picked())
        assertEquals(2, desk.state.value.drafts.pending.size)
    }

    @Test
    fun whatIsLeftOnAnotherPageIsThenHeldOnThatPage() {
        val beside = line(0.5f, on = next)
        desk.drew(upper)
        desk.drew(beside)
        desk.pick(Tool.SELECT)
        desk.selecting.selectAcross(
            listOf(page, next).map { it to Loop.box(PagePoint(0.1f, 0.1f), PagePoint(0.9f, 0.9f)) },
        )
        assertEquals(2, picked()?.all?.size)

        desk.selecting.unpickAcross(listOf(page to Loop.box(PagePoint(0.1f, 0.1f), PagePoint(0.9f, 0.9f))))

        assertEquals(next, picked()?.page)
        assertEquals(listOf<PageAnnotation>(beside), picked()?.all)
    }

    @Test
    fun turningToOtherPagesLetsGoOfWhatIsPickedAndOfTheStepsButKeepsWhatIsDrawnAndCopied() {
        drawBothAndPickThem()
        desk.selecting.copy()
        desk.undo()
        assertTrue(desk.state.value.drafts.canRedo)
        desk.redo()
        desk.selecting.selectAll(listOf(page))

        desk.selecting.pagesTurned()

        val now = desk.state.value
        assertNull(now.selection)
        assertFalse(now.drafts.canUndo)
        assertFalse(now.drafts.canRedo)
        assertEquals(listOf<PageAnnotation>(upper, lower), now.drafts.pending)
        assertEquals(2, now.clipboard.size)
    }

    private companion object {
        const val SIDE = 200
        const val STEP_MILLIS = 16L
    }
}
