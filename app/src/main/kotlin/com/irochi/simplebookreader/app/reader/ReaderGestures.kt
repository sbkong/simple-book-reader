package com.irochi.simplebookreader.app.reader

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.common.LocalPenSeen
import com.irochi.simplebookreader.app.common.PenSeen
import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.Side
import kotlin.math.abs

/**
 * Two fingers zoom, one finger drags a zoomed page, a sideways swipe on a page that fits turns it,
 * and a tap on the left or right third turns toward that side. A tap on the middle third is
 * reported on its own.
 */
@Composable
fun Modifier.readerGestures(handler: ReaderGestureHandler): Modifier {
    val current by rememberUpdatedState(handler)
    val seen = LocalPenSeen.current
    return pointerInput(seen) {
        val beside = HandBesideThePen(elsewhere = seen)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (beside.keepsOff(down.type, current.pen())) leaveAlone(beside) else followTouch(down) { current }
        }
    }
}

/** Lets a touch that turns nothing run its course, noting for as long as it lasts that the pen is here. */
private suspend fun AwaitPointerEventScope.leaveAlone(beside: HandBesideThePen) {
    do {
        val event = awaitPointerEvent()
        beside.seen(event.changes.first().type)
    } while (event.changes.any { it.pressed })
}

/**
 * Tells the touches that must turn nothing: a pen whenever it is for writing, and while it writes
 * the hand beside it, which is any finger that lands while the pen is down or soon after it was.
 */
internal class HandBesideThePen(
    private val elsewhere: PenSeen? = null,
    private val now: () -> Long = SystemClock::uptimeMillis,
) {
    private var penLastSeen: Long? = null

    fun seen(touch: PointerType) {
        if (touch.isPen) penLastSeen = now()
    }

    fun keepsOff(touch: PointerType, pen: PenOnPage): Boolean {
        seen(touch)
        val writes = pen != PenOnPage.TURNS
        return writes && (touch.isPen || (pen == PenOnPage.WRITES && penWasJustHere()))
    }

    private fun penWasJustHere(): Boolean =
        (penLastSeen?.let { now() - it < QUIET_MILLIS } ?: false) || elsewhere?.within(QUIET_MILLIS) == true

    private companion object {
        /** As long as the ink engine takes fingers for a resting hand after the pen was used. */
        const val QUIET_MILLIS = 5_000L
    }
}

/** Follows the touch that began with [down] until the fingers lift, and tells the handler what it came to. */
private suspend fun AwaitPointerEventScope.followTouch(down: PointerInputChange, handler: () -> ReaderGestureHandler) {
    val swipesTurnPages = !handler().pageIsWiderThanScreen()
    val touch = Touch(viewConfiguration.touchSlop)
    val putBack = handler().kept()
    val meant = followUntilFingersLift(touch, { handler().pen() != PenOnPage.TURNS }) { step ->
        handler().transform(step.measuredFrom(size))
        handler().pulled(touch.pullWhen(swipesTurnPages))
    }
    if (!meant) {
        putBack()
        return handler().letGo()
    }
    val lasted = currentEvent.changes.first().uptimeMillis - down.uptimeMillis
    touch.report(Lifted(down.position, size, swipesTurnPages, taken(down, lasted, handler().pen())), handler())
}

/**
 * Whether a touch that has lifted is not one to turn by. Something on the page, a tape for one,
 * may have taken it. Beside a pen that writes it is otherwise: the surface under the pen takes
 * every finger for itself, so that tells nothing, and a hand resting there is told from a finger
 * that taps by how long it stayed.
 */
internal fun taken(down: PointerInputChange, lastedMillis: Long, pen: PenOnPage): Boolean =
    if (pen == PenOnPage.WRITES) lastedMillis > QUICK_TAP_MILLIS else down.isConsumed

/**
 * Follows the fingers until they lift. False when they turn out not to have meant anything: the
 * device took the touch back, as it does with a palm, or, where a pen [writes], the pen came down
 * while they were there, which makes them the hand that holds it. Nothing they do after that counts.
 */
private suspend fun AwaitPointerEventScope.followUntilFingersLift(
    touch: Touch,
    writes: () -> Boolean,
    onStep: (Pinch) -> Unit,
): Boolean {
    var meant = true
    do {
        val event = awaitPointerEvent()
        if (event.takenBack || (writes() && event.hasPenDown)) meant = false
        if (meant) touch.follow(event)?.let(onStep)
    } while (event.changes.any { it.pressed })
    return meant
}

/** Whether the device took a touch back: its lift comes already used up by nobody here. */
internal val PointerEvent.takenBack: Boolean
    get() = changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }

internal val PointerEvent.hasPenDown: Boolean get() = changes.any { it.pressed && it.type.isPen }

internal val PointerType.isPen: Boolean get() = this == PointerType.Stylus || this == PointerType.Eraser

/** Follows one touch from first finger down to last finger up. */
internal class Touch(private val slop: Float) {
    private var dragged = Offset.Zero
    private var fingers = 1
    private var moved = false
    private var zoomed = 1f

    /** Returns the change this event makes to the page, with its focus in screen coordinates, if any. */
    fun follow(event: PointerEvent): Pinch? {
        fingers = maxOf(fingers, event.changes.count { it.pressed })
        val zoom = event.calculateZoom()
        val pan = event.calculatePan()
        val focus = event.calculateCentroid(useCurrent = false)
        dragged += pan
        zoomed *= zoom
        if (zoom != 1f || dragged.getDistance() > slop) moved = true
        if (!moved || !focus.isSpecified) return null
        event.changes.forEach { if (it.positionChanged()) it.consume() }
        return Pinch(zoom, pan.x, pan.y, focus.x, focus.y)
    }

    /** How far one finger has dragged sideways, when sideways is where it is mostly going; otherwise nothing. */
    val pull: Float get() = dragged.x.takeIf { fingers == 1 && abs(dragged.x) >= abs(dragged.y) } ?: 0f

    /** The pull on pages that a sideways drag turns; on others a drag moves the page and pulls nothing. */
    fun pullWhen(swipesTurnPages: Boolean): Float = if (swipesTurnPages) pull else 0f

    /** Which side to turn toward now that the fingers are up, if this touch was a tap or a swipe. */
    fun turnFor(start: Offset, area: IntSize, swipesTurnPages: Boolean): Side? = when {
        fingers > 1 -> null
        !moved -> tappedSide(start, area)
        swipesTurnPages -> swipedToward()
        else -> null
    }

    /** Tells [handler] what this touch came to now that the fingers are up: a turn, a tap on the middle, or nothing. */
    fun report(lifted: Lifted, handler: ReaderGestureHandler) {
        val side = turnFor(lifted.start, lifted.area, lifted.swipesTurnPages).takeUnless { lifted.taken }
        if (side != null) return handler.turnToward(side)
        handler.letGo()
        if (!lifted.taken && tappedMiddle(lifted.start, lifted.area)) handler.tappedMiddle()
    }

    /** Whether this touch was one finger tapping the middle, where a tap turns nothing. */
    fun tappedMiddle(start: Offset, area: IntSize): Boolean =
        fingers == 1 && !moved && tappedSide(start, area) == null

    /**
     * Which side two fingers swiped toward, when that is what they did: the page fits, and the
     * fingers moved together sideways rather than apart or together as in a pinch.
     */
    fun twoFingerTurn(swipesTurnPages: Boolean): Side? =
        if (swipesTurnPages && abs(zoomed - 1f) < PINCH_SLACK) swipedToward() else null

    private fun tappedSide(position: Offset, area: IntSize): Side? = when {
        position.x < area.width / EDGE_FRACTION -> Side.LEFT
        position.x > area.width - area.width / EDGE_FRACTION -> Side.RIGHT
        else -> null
    }

    /** Dragging the page to the left pulls in what lies to the right, and the reverse. */
    private fun swipedToward(): Side? = when {
        abs(dragged.x) < SWIPE_THRESHOLD_PX || abs(dragged.x) < abs(dragged.y) -> null
        dragged.x < 0 -> Side.RIGHT
        else -> Side.LEFT
    }
}

/**
 * Where a touch began, the area it was in, and whether a sideways swipe there turns the page. A
 * touch that something on the page had [taken], a tape for one, turns nothing.
 */
internal class Lifted(val start: Offset, val area: IntSize, val swipesTurnPages: Boolean, val taken: Boolean = false)

/** Moves the focus of a gesture step from the corner of the area to its centre, where zoom is measured from. */
internal fun Pinch.measuredFrom(area: IntSize) =
    copy(focusX = focusX - area.width / 2f, focusY = focusY - area.height / 2f)

private const val EDGE_FRACTION = 3
private const val QUICK_TAP_MILLIS = 400L
private const val SWIPE_THRESHOLD_PX = 80f

/** Two fingers swiping together never keep exactly their distance; this much change is not a pinch. */
private const val PINCH_SLACK = 0.15f
