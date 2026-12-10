package com.irochi.simplebookreader.app

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.epub.PagesFrame
import com.irochi.simplebookreader.app.epub.SideDrag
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
}
