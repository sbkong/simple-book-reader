package com.irochi.simplebookreader.app.reader

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.common.LocalPenSeen
import com.irochi.simplebookreader.app.common.PenSeen

/**
 * While a tool is in hand one finger or the pen draws, so the page is moved with two fingers: a
 * pinch zooms, a drag moves a zoomed page, and a sideways swipe turns a page that fits. The
 * touches are taken before the drawing layers see them, and a line the first finger had begun is
 * dropped. Nothing happens while a pen is on the screen or was a moment ago: fingers there are the
 * hand that holds it.
 */
@Composable
fun Modifier.twoFingerGestures(handler: ReaderGestureHandler): Modifier {
    val current by rememberUpdatedState(handler)
    val seen = LocalPenSeen.current
    val fingers = remember(seen) { TwoFingers(elsewhere = seen) }
    return pointerInput(fingers) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val move = PageMove(current, viewConfiguration.touchSlop)
            val took = followTwoFingers(fingers) { move.step(it, size) }
            if (fingers.wereAHand) move.putBack() else move.finish(took)
        }
    }
}

/** One move of the page with two fingers: it follows the fingers, and may end as a turn of the page. */
private class PageMove(private val handler: ReaderGestureHandler, slop: Float) {
    private val touch = Touch(slop)

    // Asked before the fingers move anything: a page that is zoomed is dragged, not turned.
    private val swipesTurnPages = !handler.pageIsWiderThanScreen()

    /** Puts the page back as the fingers found it. */
    val putBack: () -> Unit = handler.kept()

    fun step(event: PointerEvent, area: IntSize) {
        touch.follow(event)?.let { handler.transform(it.measuredFrom(area)) }
    }

    fun finish(took: Boolean) {
        if (took) touch.twoFingerTurn(swipesTurnPages)?.let(handler::turnToward)
    }
}

/**
 * In one long column of pages, two fingers enlarge it, shrink it and move it: sideways while it
 * is enlarged, and up and down by scrolling. While a tool is in hand that is the only way to scroll.
 */
@Composable
internal fun Modifier.twoFingerColumn(list: LazyListState, zoom: ColumnZoom): Modifier {
    val seen = LocalPenSeen.current
    val fingers = remember(seen) { TwoFingers(elsewhere = seen) }
    return pointerInput(list, zoom, fingers) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            followTwoFingers(fingers) { event ->
                val focus = event.calculateCentroid(useCurrent = false)
                if (focus.isSpecified) {
                    val step = ColumnStep(event.calculateZoom(), event.calculatePan(), focus)
                    list.dispatchRawDelta(zoom.moved(step, size))
                }
            }
        }
    }
}

/**
 * Watches a touch until every finger has lifted. From the moment two fingers are down, each event
 * is given to [onStep] and kept from everything below. True when that happened.
 */
private suspend fun AwaitPointerEventScope.followTwoFingers(
    fingers: TwoFingers,
    onStep: (PointerEvent) -> Unit,
): Boolean {
    fingers.begin()
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val down = event.changes.filter { it.pressed }
        val pen = down.any { it.type == PointerType.Stylus || it.type == PointerType.Eraser }
        if (event.takenBack) fingers.takenBack()
        if (fingers.moveThePage(down.size, pen)) {
            onStep(event)
            event.changes.forEach { it.consume() }
        }
    } while (event.changes.any { it.pressed })
    return fingers.took
}

/**
 * Decides whether the fingers on the screen are moving the page. Two fingers do, from the moment
 * the second lands until all have lifted, unless a pen is down or was within the last few seconds:
 * then they are taken for the hand resting beside it.
 */
internal class TwoFingers(
    private val elsewhere: PenSeen? = null,
    private val now: () -> Long = SystemClock::uptimeMillis,
) {
    private var penLastSeen: Long? = null

    /** Whether this touch has become one that moves the page. */
    var took = false
        private set

    /**
     * Whether fingers that were moving the page turned out to be the hand that holds a pen: the
     * pen came down while they were there, or the device took them back as it does a palm.
     */
    var wereAHand = false
        private set

    /** A new touch starts: the first finger has landed. */
    fun begin() {
        took = false
        wereAHand = false
    }

    fun moveThePage(down: Int, pen: Boolean): Boolean {
        if (pen) penLastSeen = now()
        if (pen && took) takenBack()
        if (!took && !wereAHand) took = down >= 2 && !pen && !penWasJustHere()
        return took
    }

    /** The fingers moving the page are not ones that meant to: they move it no further. */
    fun takenBack() {
        wereAHand = wereAHand || took
        took = false
    }

    private fun penWasJustHere(): Boolean =
        (penLastSeen?.let { now() - it < QUIET_MILLIS } ?: false) || elsewhere?.within(QUIET_MILLIS) == true

    private companion object {
        /** As long as the ink engine takes fingers for a resting hand after the pen was used. */
        const val QUIET_MILLIS = 5_000L
    }
}
