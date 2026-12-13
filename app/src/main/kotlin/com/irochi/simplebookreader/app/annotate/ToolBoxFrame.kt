package com.irochi.simplebookreader.app.annotate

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
    var carried by remember { mutableStateOf(Offset.Zero) }
    var boxAt by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val far = with(LocalDensity.current) { FAR.dp.toPx() }
    val carry = Modifier
        .onGloballyPositioned { boxAt = it }
        .heldAndCarried(
            onCarry = { carried += it },
            onDrop = { spot ->
                val dropped = boxAt?.takeIf { it.isAttached }?.localToRoot(spot) ?: Offset.Zero
                seat.onMoved(sideAfterDrop(side, carried.getDistance(), far, dropped, room))
                carried = Offset.Zero
            },
        )
    Layout(
        content = {
            Box { pages() }
            Box { over() }
            Box(carry) {
                Box(
                    Modifier.graphicsLayer {
                        translationX = carried.x
                        translationY = carried.y
                        alpha = if (carried == Offset.Zero) 1f else CARRIED_ALPHA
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
