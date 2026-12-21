package com.irochi.simplebookreader.app

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.epub.Landed
import com.irochi.simplebookreader.app.epub.PagesFrame
import com.irochi.simplebookreader.app.epub.SideDrag
import com.irochi.simplebookreader.app.epub.TakenTouch
import com.irochi.simplebookreader.domain.reading.PageAsk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A sideways drag is taken from the engine's pages and told as a pull; every other touch is left to them. */
@RunWith(RobolectricTestRunner::class)
class PagesFrameTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val asked = mutableListOf<PageAsk>()
    private val reached = mutableListOf<Int>()
    private val frame = PagesFrame(context).apply {
        onAsk = { asked += it }
        // The pages take every touch that comes to them, as the engine's do.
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
    private val began = SystemClock.uptimeMillis()

    private fun touch(action: Int, x: Float, y: Float, after: Long = 10) {
        val event = MotionEvent.obtain(began, began + after, action, x, y, 0)
        assertTrue(frame.dispatchTouchEvent(event))
        event.recycle()
    }

    @Test
    fun aTapIsLeftToThePages() {
        touch(MotionEvent.ACTION_DOWN, 400f, 300f)
        touch(MotionEvent.ACTION_UP, 400f, 300f)

        assertTrue(asked.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), reached)
    }

    @Test
    fun aSidewaysDragIsTakenFromThePagesAndToldAsAPullUntilTheFingerLifts() {
        touch(MotionEvent.ACTION_DOWN, 400f, 300f)
        touch(MotionEvent.ACTION_MOVE, 400f - slop - 20f, 302f)
        touch(MotionEvent.ACTION_MOVE, 250f, 305f)
        touch(MotionEvent.ACTION_UP, 200f, 305f)

        val pulls = listOf(PageAsk.Pulled(-slop - 20f), PageAsk.Pulled(-150f), PageAsk.Released(-200f))
        assertEquals(pulls, asked)
        assertEquals("the pages only hear that the touch was called off", MotionEvent.ACTION_CANCEL, reached.last())
        assertFalse(MotionEvent.ACTION_UP in reached)
    }

    @Test
    fun aDragUpOrDownOrOneBegunAfterTheFingerRestedIsLeftToThePages() {
        touch(MotionEvent.ACTION_DOWN, 400f, 300f)
        touch(MotionEvent.ACTION_MOVE, 410f, 300f + slop + 60f)
        touch(MotionEvent.ACTION_UP, 410f, 400f)

        val patience = ViewConfiguration.getLongPressTimeout().toLong()
        touch(MotionEvent.ACTION_DOWN, 400f, 300f)
        touch(MotionEvent.ACTION_MOVE, 200f, 300f, after = patience + 50)
        touch(MotionEvent.ACTION_UP, 200f, 300f, after = patience + 60)

        assertTrue(asked.isEmpty())
        assertFalse(MotionEvent.ACTION_CANCEL in reached)
    }

    @Test
    fun aDragThatIsCalledOffPutsThePagesBack() {
        touch(MotionEvent.ACTION_DOWN, 400f, 300f)
        touch(MotionEvent.ACTION_MOVE, 200f, 300f)
        touch(MotionEvent.ACTION_CANCEL, 200f, 300f)

        assertEquals(listOf(PageAsk.Pulled(-200f), PageAsk.Released(0f)), asked)
    }

    @Test
    fun theWatchKnowsADragByItsWayAndItsHasteAndForgetsItWhenTheFingerLifts() {
        val watch = SideDrag(slop = 10f, patience = 400)
        assertNull("no finger is down", watch.moved(50f, 0f, at = 5))

        watch.down(100f, 100f, at = 0)
        assertNull("within the spot it began on", watch.moved(108f, 100f, at = 20))
        assertNull("more down than across", watch.moved(120f, 140f, at = 30))
        assertEquals(30f, watch.moved(130f, 110f, at = 40))
        assertTrue(watch.dragging)
        assertEquals("once dragging it stays so, whatever the way", 2f, watch.moved(102f, 190f, at = 900))

        watch.up()
        assertFalse(watch.dragging)
        assertNull(watch.moved(300f, 100f, at = 950))

        watch.down(100f, 100f, at = 1000)
        assertNull("the finger rested first", watch.moved(200f, 100f, at = 1500))
    }

    /** Takes what lands when [wanted] says so, and notes where the touch went and how it ended. */
    private class Taking(val wanted: (Landed) -> Boolean) : TakenTouch {
        val went = mutableListOf<Pair<Float, Float>>()
        var lifted: Boolean? = null

        fun takes(landed: Landed): TakenTouch? = takeIf { wanted(landed) }

        override fun moved(x: Float, y: Float) {
            went += x to y
        }

        override fun ended(lifted: Boolean) {
            this.lifted = lifted
        }
    }

    private fun pen(action: Int, x: Float, y: Float, button: Int = 0) {
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_STYLUS
        }
        val at = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = 1f
            size = 1f
        }
        val source = android.view.InputDevice.SOURCE_STYLUS
        val event = MotionEvent.obtain(
            began, began + 10, action, 1, arrayOf(pointer), arrayOf(at), 0, button, 1f, 1f, 0, 0, source, 0,
        )
        assertTrue(frame.dispatchTouchEvent(event))
        event.recycle()
    }

    @Test
    fun aTouchTheInkTakesIsToldToItAndThePagesHearNothingOfIt() {
        val taking = Taking { it.penTip }
        frame.inkTakes = taking::takes

        pen(MotionEvent.ACTION_DOWN, 400f, 300f)
        pen(MotionEvent.ACTION_MOVE, 420f, 310f)
        pen(MotionEvent.ACTION_MOVE, 300f, 320f)
        pen(MotionEvent.ACTION_UP, 300f, 320f)

        assertEquals(listOf(420f to 310f, 300f to 320f), taking.went)
        assertEquals(true, taking.lifted)
        assertTrue("the pages heard nothing: $reached", reached.isEmpty())
        assertTrue("nor was a drag of the pages told", asked.isEmpty())
    }

    @Test
    fun aTouchTheInkLeavesGoesToThePagesAsItAlwaysDid() {
        val taking = Taking { it.penTip }
        frame.inkTakes = taking::takes

        touch(MotionEvent.ACTION_DOWN, 400f, 300f)
        touch(MotionEvent.ACTION_UP, 400f, 300f)
        pen(MotionEvent.ACTION_DOWN, 400f, 300f, button = MotionEvent.BUTTON_STYLUS_PRIMARY)
        pen(MotionEvent.ACTION_UP, 400f, 300f, button = MotionEvent.BUTTON_STYLUS_PRIMARY)

        assertTrue(taking.went.isEmpty())
        assertNull(taking.lifted)
        val tap = listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)
        assertEquals("a finger, and a pen with its button held, reach the pages", tap + tap, reached)
    }

    @Test
    fun aTouchTakenThatIsCalledOffIsToldSoAndTheNextOneIsOfferedAnew() {
        val taking = Taking { it.penTip }
        frame.inkTakes = taking::takes

        pen(MotionEvent.ACTION_DOWN, 400f, 300f)
        pen(MotionEvent.ACTION_CANCEL, 400f, 300f)
        assertEquals(false, taking.lifted)

        touch(MotionEvent.ACTION_DOWN, 400f, 300f)
        touch(MotionEvent.ACTION_UP, 400f, 300f)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), reached)
    }
}
