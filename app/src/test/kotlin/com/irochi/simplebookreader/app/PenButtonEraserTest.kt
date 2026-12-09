package com.irochi.simplebookreader.app

import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A pen held by its side button erases instead of drawing, as the S Pen does in other note apps. */
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class PenButtonEraserTest {
    @get:Rule
    val compose = createComposeRule()

    private val erased = mutableListOf<PagePoint>()
    private val drawn = mutableListOf<PageAnnotation>()
    private val started = mutableListOf<Boolean>()
    private val notes = mutableListOf<PagePoint>()
    private val actions = object : InkActions {
        override fun drew(annotation: PageAnnotation) {
            drawn += annotation
        }

        override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) {
            erased += at
            started += starts
        }

        override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit

        override fun askNote(page: PageIndex, at: PagePoint) {
            notes += at
        }
    }
    private lateinit var screen: View

    private fun show(tool: Tool) {
        compose.setContent {
            screen = LocalView.current
            Box(Modifier.size(SIDE.dp)) {
                val ink = InkLayer(DeskState(tool = tool), actions)
                PageInk(PageIndex(0), ContentBounds.WHOLE_PAGE, ink, Modifier.size(SIDE.dp))
            }
        }
        compose.waitForIdle()
    }

    /** A pen drawn across the middle of the page, from left to right. */
    private fun stroke(toolType: Int, buttons: Int) {
        val down = MotionEvent.ACTION_DOWN
        val move = MotionEvent.ACTION_MOVE
        val steps = listOf(down to 40f, move to 100f, move to 160f, MotionEvent.ACTION_UP to 160f)
        compose.runOnUiThread {
            steps.forEachIndexed { at, (action, x) ->
                // The button is let go as the pen lifts.
                val held = if (action == MotionEvent.ACTION_UP) 0 else buttons
                screen.dispatchTouchEvent(penEvent(action, x, at, toolType, held))
            }
        }
        compose.waitForIdle()
    }

    private fun penEvent(action: Int, x: Float, step: Int, toolType: Int, buttons: Int): MotionEvent {
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            this.toolType = toolType
        }
        val place = MotionEvent.PointerCoords().apply {
            this.x = x
            y = SIDE / 2f
            pressure = 0.5f
            size = 0.1f
        }
        val time = step * STEP_MILLIS
        return MotionEvent.obtain(
            0L, time, action, 1, arrayOf(pointer), arrayOf(place), 0, buttons, 1f, 1f, 0, 0,
            InputDevice.SOURCE_STYLUS, 0,
        )
    }

    @Test
    fun aPenWithItsButtonHeldErasesAlongItsWayAndDrawsNothing() {
        show(Tool.PEN)

        stroke(MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY)

        assertTrue("erased along the way: $erased", erased.size >= 3)
        assertEquals(0.2f, erased.first().x, NEAR)
        assertEquals(0.8f, erased.last().x, NEAR)
        assertTrue("nothing is drawn with it", drawn.isEmpty())
        assertEquals("one pass: it starts where the pen lands", listOf(true), started.filter { it })
        assertTrue(started.first())
    }

    @Test
    fun aFingerDrawsEvenIfAButtonIsReportedWithIt() {
        show(Tool.PEN)

        stroke(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.BUTTON_STYLUS_PRIMARY)

        assertTrue("only a pen has the button: $erased", erased.isEmpty())
        assertEquals(1, drawn.size)
    }

    @Test
    fun theSamePenWithoutTheButtonDrawsAsBefore() {
        show(Tool.PEN)

        stroke(MotionEvent.TOOL_TYPE_STYLUS, buttons = 0)

        assertEquals(1, drawn.size)
        assertTrue(erased.isEmpty())
    }

    @Test
    fun theEraserEndOfAPenErasesWithoutAnyButton() {
        show(Tool.HIGHLIGHTER)

        stroke(MotionEvent.TOOL_TYPE_ERASER, buttons = 0)

        assertTrue(erased.size >= 3)
        assertTrue(drawn.isEmpty())
    }

    @Test
    fun withTheNoteToolTheButtonErasesInsteadOfPinningANote() {
        show(Tool.NOTE)

        stroke(MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY)

        assertTrue(erased.isNotEmpty())
        assertTrue(notes.isEmpty())
    }

    @Test
    fun whileNoToolIsInHandTheButtonDoesNothing() {
        show(Tool.NONE)

        stroke(MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY)

        assertTrue(erased.isEmpty() && drawn.isEmpty())
    }

    private companion object {
        const val SIDE = 200
        const val STEP_MILLIS = 16L
        const val NEAR = 0.02f
    }
}
