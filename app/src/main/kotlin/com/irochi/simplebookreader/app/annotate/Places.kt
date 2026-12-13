package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.BoxSide

/**
 * The room the tool box keeps clear at the top and the bottom of the pages, in pixels, for what
 * floats there: the book's buttons, and the bar that moves through the book. [gap] is the room
 * left in the row of the book's buttons between its two plates, where there is such a row: a
 * tool box at the top that fits there lies in it, beside the buttons and not under them.
 */
class BoxClearance(val top: Int = 0, val bottom: Int = 0, val gap: IntRect? = null) {
    /** The same, with the gap measured from [corner], the corner of the room the tool box floats in. */
    fun seenFrom(corner: IntOffset): BoxClearance = BoxClearance(top, bottom, gap?.translate(-corner.x, -corner.y))
}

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
    val gap = clear.gap
    val fits = gap != null && side == BoxSide.TOP && box.width in 1..gap.width
    return if (gap != null && fits) inTheRow(gap, box, room, clear) else alongItsSide(side, box, room, clear)
}

/** The tool box along [side], in the middle of it: the box is only as long as its tools need. */
private fun alongItsSide(side: BoxSide, box: IntSize, room: IntSize, clear: BoxClearance): Places {
    val tallest = (room.height - clear.top - clear.bottom).coerceAtLeast(0)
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

/** The tool box in the [gap] of the row of buttons: in its middle, with the room under the row all left free. */
private fun inTheRow(gap: IntRect, box: IntSize, room: IntSize, clear: BoxClearance): Places {
    val corner = IntOffset(gap.left + (gap.width - box.width) / 2, gap.top + (gap.height - box.height) / 2)
    val tallest = (room.height - clear.top - clear.bottom).coerceAtLeast(0)
    return Places(corner, tallest, IntRect(0, clear.top, room.width, room.height - clear.bottom))
}

/**
 * The side the tool box is at after being let go at [spot] in a room of [room]. Held and let go
 * without having been carried at least [far], it stays where it was.
 */
internal fun sideAfterDrop(now: BoxSide, carried: Float, far: Float, spot: Offset, room: Rect): BoxSide =
    if (carried < far) now else BoxSide.nearest(spot.x - room.left, spot.y - room.top, room.width, room.height)
