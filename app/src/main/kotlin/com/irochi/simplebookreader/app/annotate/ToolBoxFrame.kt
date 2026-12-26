package com.irochi.simplebookreader.app.annotate

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import com.irochi.simplebookreader.app.common.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.annotation.BoxSide
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The pages with the tool box floating over them along one side. Pressing on the tool box and
 * holding picks it up; let go, it settles along the side nearest to the finger, and its seat is
 * told which. The pages keep everything they are doing when the tool box changes sides. [over]
 * lies over the pages in the room the tool box and the floating bars leave free, as the bar for
 * what is picked does.
 */
@Composable
fun ToolBoxFrame(
    seat: BoxSeat,
    box: @Composable () -> Unit,
    over: @Composable () -> Unit = {},
    pages: @Composable () -> Unit,
) {
    val side = seat.side
    var room by remember { mutableStateOf(Rect.Zero) }
    var boxAt by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val far = with(LocalDensity.current) { FAR.dp.toPx() }
    val scope = rememberCoroutineScope()
    val away = remember { AwayFromItsSeat(scope) }
    val carry = Modifier
        .onPlaced { away.seated(it.positionInParent(), it.size) }
        .onGloballyPositioned { boxAt = it }
        .heldAndCarried(
            onCarry = away::carried,
            onDrop = { spot ->
                val dropped = boxAt?.takeIf { it.isAttached }?.localToRoot(spot) ?: Offset.Zero
                seat.onMoved(sideAfterDrop(side, away.by.getDistance(), far, dropped, room))
                away.dropped()
            },
        )
    Layout(
        content = {
            Box { pages() }
            Box { over() }
            Box(carry) {
                Box(
                    Modifier.graphicsLayer {
                        translationX = away.by.x
                        translationY = away.by.y
                        alpha = if (away.inHand) CARRIED_ALPHA else 1f
                    },
                ) { box() }
            }
        },
        modifier = Modifier.fillMaxSize().onGloballyPositioned { room = it.boundsInRoot() },
    ) { (pagesSlot, overSlot, boxSlot), constraints ->
        val whole = IntSize(constraints.maxWidth, constraints.maxHeight)
        // The pages have the whole room; the tool box floats over them, clear of what floats above and below.
        val pagesPlaced = pagesSlot.measure(Constraints.fixed(whole.width, whole.height))
        val clear = seat.clearOf.seenFrom(IntOffset(room.left.roundToInt(), room.top.roundToInt()))
        val tallest = placesFor(side, IntSize.Zero, whole, clear).tallest
        val boxPlaced = boxSlot.measure(Constraints(maxWidth = whole.width, maxHeight = tallest))
        val places = placesFor(side, IntSize(boxPlaced.width, boxPlaced.height), whole, clear)
        val free = places.free
        val overPlaced = overSlot.measure(Constraints.fixed(free.width.coerceAtLeast(0), free.height.coerceAtLeast(0)))
        layout(whole.width, whole.height) {
            pagesPlaced.place(IntOffset.Zero)
            overPlaced.place(free.left, free.top)
            boxPlaced.place(places.box)
        }
    }
}

/**
 * How far the tool box is from its seat just now. A finger carries it away, and let go it glides
 * home; and when its seat is moved, as when the bars over a book come or go, or the box is given
 * another side, it glides from where it was to where its seat now is. It never jumps.
 */
@Stable
private class AwayFromItsSeat(private val scope: CoroutineScope) {
    private val gone = Animatable(Offset.Zero, Offset.VectorConverter)
    private var seat: Offset? = null
    private var size = IntSize.Zero

    /** Whether a finger is carrying it. */
    var inHand by mutableStateOf(false)
        private set

    val by: Offset get() = gone.value

    /**
     * The box has been placed [at] a spot, [large] as it is: from another seat it glides here.
     * It is its middle that glides from where it was: given another side the box lies the other
     * way, and it is its middle that stays under the finger that let it go.
     */
    fun seated(at: Offset, large: IntSize) {
        val middle = at + Offset(large.width / 2f, large.height / 2f)
        val before = seat
        val was = size
        seat = middle
        size = large
        // A box that was not there yet, having no size, comes into sight where it belongs.
        val moved = before != null && before != middle && was.width > 0 && was.height > 0
        if (moved) glideFrom(gone.value + (checkNotNull(before) - middle))
    }

    fun carried(further: Offset) {
        inHand = true
        val to = gone.value + further
        check(!scope.launch { gone.snapTo(to) }.isCancelled)
    }

    fun dropped() {
        inHand = false
        glideFrom(gone.value)
    }

    private fun glideFrom(start: Offset) {
        val gliding = scope.launch {
            gone.snapTo(start)
            gone.animateTo(Offset.Zero, Motion.move())
        }
        check(!gliding.isCancelled)
    }
}

/**
 * Takes a press that is held still for as long as a long press takes, and from then on every move
 * of that finger, before anything inside sees it: a button under the finger is not pressed, and
 * the row does not scroll. [onCarry] is told each move, and [onDrop] where the finger let go.
 */
@Composable
private fun Modifier.heldAndCarried(onCarry: (Offset) -> Unit, onDrop: (Offset) -> Unit): Modifier {
    val carry by rememberUpdatedState(onCarry)
    val drop by rememberUpdatedState(onDrop)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (heldStill(down)) drop(carried(down) { carry(it) })
        }
    }
}

/** Whether the finger stays down, and where it landed, for as long as a long press takes. */
private suspend fun AwaitPointerEventScope.heldStill(down: PointerInputChange): Boolean {
    val left = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var still = true
        while (still) {
            val now = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            still = staysPut(now, down.position, viewConfiguration.touchSlop)
        }
    }
    return left == null
}

/** Whether the finger is still down and no further than [slop] from where it landed. */
private fun staysPut(now: PointerInputChange?, landed: Offset, slop: Float): Boolean =
    now != null && now.pressed && (now.position - landed).getDistance() <= slop

/** Follows the finger until it lifts, keeping each move from everything inside. Returns where it lifted. */
private suspend fun AwaitPointerEventScope.carried(down: PointerInputChange, onCarry: (Offset) -> Unit): Offset {
    var at = down.position
    var held = true
    while (held) {
        val now = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
        held = now != null && now.pressed
        if (now != null) {
            onCarry(now.position - at)
            at = now.position
            now.consume()
        }
    }
    return at
}

/** Carried less far than this many dp, the tool box stays where it was. */
private const val FAR = 48
private const val CARRIED_ALPHA = 0.8f
