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
 * A touch that has just landed on the pages: where, and whether it is the tip of a pen with no
 * button held. It has left the spot it landed on once it is more than [slop] pixels from it.
 */
internal class Landed(val x: Float, val y: Float, val penTip: Boolean, val slop: Float = 0f)

/** A touch taken from the pages for as long as it lasts. */
internal interface TakenTouch {
    fun moved(x: Float, y: Float)

    /** The touch is over: it [lifted], or it was called off. */
    fun ended(lifted: Boolean)
}

/**
 * Holds the engine's pages and takes a sideways drag away from them. Left with it, the engine
 * scrolls its pages with the finger and turns them itself when the finger lifts; here the drag is
 * told to [onAsk] instead, and the pages below only hear that the touch was called off.
 */
internal class PagesFrame(context: Context) : FrameLayout(context) {
    var onAsk: (PageAsk) -> Unit = {}

    /** Without this a pen turns nothing: its drag pulls no page, and its tap never reaches the pages. */
    var penTurns = true
    private var penKeptOff = false

    /**
     * What is drawn on the pages may take a touch that lands on them while they are read, as a
     * pen that begins annotating: the pages hear nothing of a touch taken. Null leaves it to them.
     */
    var inkTakes: (Landed) -> TakenTouch? = { null }
    private var byInk: TakenTouch? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val drag = SideDrag(
        slop = slop,
        patience = ViewConfiguration.getLongPressTimeout().toLong(),
    )

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
        if (event.actionMasked == MotionEvent.ACTION_DOWN) offered(event) || watch(event) else watch(event)

    // A drag of the pages is not something an accessibility service would perform as a click.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = byInk?.let { followed(it, event) } ?: watch(event)

    /** Offers the touch that lands to what is drawn on the pages; true when it is taken. */
    private fun offered(event: MotionEvent): Boolean {
        val tip = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS &&
            event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY == 0
        byInk = inkTakes(Landed(event.x, event.y, tip, slop))
        return byInk != null
    }

    /** Tells whoever took the touch where it goes, every spot of it, until it is over. */
    private fun followed(taken: TakenTouch, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                repeat(event.historySize) { taken.moved(event.getHistoricalX(it), event.getHistoricalY(it)) }
                taken.moved(event.x, event.y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                byInk = null
                taken.ended(lifted = event.actionMasked == MotionEvent.ACTION_UP)
            }
        }
        return true
    }

    /** Follows the touch; true from the moment it is a drag of the pages until the finger lifts. */
    private fun watch(event: MotionEvent): Boolean = when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> false.also { landed(event) }
        MotionEvent.ACTION_MOVE -> pulled(event)
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> lifted(event)
        else -> drag.dragging
    }

    private fun landed(event: MotionEvent) {
        val tool = event.getToolType(0)
        penKeptOff = !penTurns && (tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER)
        drag.down(event.x, event.y, event.eventTime)
    }

    /** More than one finger is not a drag of the pages. */
    private fun pulled(event: MotionEvent): Boolean {
        val by = drag.moved(event.x, event.y, event.eventTime).takeIf { event.pointerCount == 1 }
        if (by != null) ask(PageAsk.Pulled(by))
        return by != null
    }

    private fun lifted(event: MotionEvent): Boolean {
        val by = drag.moved(event.x, event.y, event.eventTime)
        drag.up()
        if (by != null) ask(PageAsk.Released(if (event.actionMasked == MotionEvent.ACTION_UP) by else 0f))
        return by != null || tapOfAPenKeptOff(event)
    }

    /** A pen kept for writing asks nothing of the pages. */
    private fun ask(ask: PageAsk) {
        if (!penKeptOff) onAsk(ask)
    }

    /**
     * A pen kept for writing that touched and soon lifted: taken from the pages, which would turn
     * by it. One that rested first is choosing words, and is left to them.
     */
    private fun tapOfAPenKeptOff(event: MotionEvent): Boolean =
        penKeptOff && event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
}
