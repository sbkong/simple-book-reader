package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.BoxSide

/**
 * The room the tool box keeps clear at the top and the bottom of the pages, in pixels, for what
 * floats there: the book's buttons, and the bar that moves through the book.
 */
class BoxClearance(val top: Int = 0, val bottom: Int = 0)

/** Where the tool box is kept: the side it lies along, what it keeps clear of, and who is told when it is moved. */
class BoxSeat(val side: BoxSide, val clearOf: BoxClearance, val onMoved: (BoxSide) -> Unit)

/**
 * Where the tool box goes over the pages: its top left corner, how tall it may be when it stands
 * on end, and the part of the room left [free] by it and by what floats at the top and the bottom.
 */
internal class Places(val box: IntOffset, val tallest: Int, val free: IntRect)

/**
 * The tool box floats over the pages along its side of the [room], clear of what floats at the
 * top and the bottom. The pages have the whole room whether the tool box is out or not, so
 * bringing it out moves nothing that is being read or written on.
 */
internal fun placesFor(side: BoxSide, box: IntSize, room: IntSize, clear: BoxClearance = BoxClearance()): Places {
    val tallest = (room.height - clear.top - clear.bottom).coerceAtLeast(0)
    // Along its side the tool box lies in the middle: it is only as long as its tools need.
    val across = ((room.width - box.width) / 2).coerceAtLeast(0)
    val down = clear.top + ((tallest - box.height) / 2).coerceAtLeast(0)
    val corner = when (side) {
        BoxSide.TOP -> IntOffset(across, clear.top)
        BoxSide.BOTTOM -> IntOffset(across, room.height - clear.bottom - box.height)
        BoxSide.LEFT -> IntOffset(0, down)
        BoxSide.RIGHT -> IntOffset(room.width - box.width, down)
    }
    val free = when (side) {
        BoxSide.TOP -> IntRect(0, clear.top + box.height, room.width, room.height - clear.bottom)
        BoxSide.BOTTOM -> IntRect(0, clear.top, room.width, room.height - clear.bottom - box.height)
        BoxSide.LEFT -> IntRect(box.width, clear.top, room.width, room.height - clear.bottom)
        BoxSide.RIGHT -> IntRect(0, clear.top, room.width - box.width, room.height - clear.bottom)
    }
    return Places(corner, tallest, free)
}

/**
 * The side the tool box is at after being let go at [spot] in a room of [room]. Held and let go
 * without having been carried at least [far], it stays where it was.
 */
internal fun sideAfterDrop(now: BoxSide, carried: Float, far: Float, spot: Offset, room: Rect): BoxSide =
    if (carried < far) now else BoxSide.nearest(spot.x - room.left, spot.y - room.top, room.width, room.height)
