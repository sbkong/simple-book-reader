package com.irochi.simplebookreader.app.epub

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.irochi.simplebookreader.domain.reading.PageAsk
import kotlin.math.abs

/**
 * Tells a finger dragging the pages sideways from every other touch. A drag is one that leaves
 * the spot it began on, more sideways than up or down, before the finger has rested there for
 * [patience] milliseconds: a finger that rests first is choosing words, not turning the page.
 */
internal class SideDrag(private val slop: Float, private val patience: Long) {
    private var from: Pair<Float, Float>? = null
    private var since = 0L

    /** Whether the touch under way has become a drag of the pages. */
    var dragging = false
        private set

    /** A finger landed at this spot at this time. */
    fun down(x: Float, y: Float, at: Long) {
        from = x to y
        since = at
        dragging = false
    }

    /** The finger is now here: how far the pages are pulled sideways, once it is dragging them; null before. */
    fun moved(x: Float, y: Float, at: Long): Float? {
        val (startX, startY) = from ?: return null
        val across = x - startX
        val began = abs(across) > slop && abs(across) > abs(y - startY) && at - since < patience
        dragging = dragging || began
        return across.takeIf { dragging }
    }

    /** The touch is over. */
    fun up() {
        from = null
        dragging = false
    }
}

/**
 * Holds the engine's pages and takes a sideways drag away from them. Left with it, the engine
 * scrolls its pages with the finger and turns them itself when the finger lifts; here the drag is
 * told to [onAsk] instead, and the pages below only hear that the touch was called off.
 */
internal class PagesFrame(context: Context) : FrameLayout(context) {
    var onAsk: (PageAsk) -> Unit = {}
    private val drag = SideDrag(
        slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        patience = ViewConfiguration.getLongPressTimeout().toLong(),
    )

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = watch(event)

    // A drag of the pages is not something an accessibility service would perform as a click.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = watch(event)

    /** Follows the touch; true from the moment it is a drag of the pages until the finger lifts. */
    private fun watch(event: MotionEvent): Boolean = when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> false.also { drag.down(event.x, event.y, event.eventTime) }
        MotionEvent.ACTION_MOVE -> pulled(event)
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> lifted(event)
        else -> drag.dragging
    }

    /** More than one finger is not a drag of the pages. */
    private fun pulled(event: MotionEvent): Boolean {
        val by = drag.moved(event.x, event.y, event.eventTime).takeIf { event.pointerCount == 1 }
        if (by != null) onAsk(PageAsk.Pulled(by))
        return by != null
    }

    private fun lifted(event: MotionEvent): Boolean {
        val by = drag.moved(event.x, event.y, event.eventTime)
        drag.up()
        if (by != null) onAsk(PageAsk.Released(if (event.actionMasked == MotionEvent.ACTION_UP) by else 0f))
        return by != null
    }
}
