package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.BoxSide

/** Where the tool box and the pages go in the room they share: each one's top left corner, and the pages' size. */
internal class Places(val box: IntOffset, val pages: IntOffset, val pagesSize: IntSize)

/** The tool box takes its side of the [room], and the pages take what is left. */
internal fun placesFor(side: BoxSide, box: IntSize, room: IntSize): Places = when (side) {
    BoxSide.TOP -> Places(IntOffset.Zero, IntOffset(0, box.height), IntSize(room.width, room.height - box.height))
    BoxSide.BOTTOM ->
        Places(IntOffset(0, room.height - box.height), IntOffset.Zero, IntSize(room.width, room.height - box.height))
    BoxSide.LEFT -> Places(IntOffset.Zero, IntOffset(box.width, 0), IntSize(room.width - box.width, room.height))
    BoxSide.RIGHT ->
        Places(IntOffset(room.width - box.width, 0), IntOffset.Zero, IntSize(room.width - box.width, room.height))
}

/**
 * The side the tool box is at after being let go at [spot] in a room of [room]. Held and let go
 * without having been carried at least [far], it stays where it was.
 */
internal fun sideAfterDrop(now: BoxSide, carried: Float, far: Float, spot: Offset, room: Rect): BoxSide =
    if (carried < far) now else BoxSide.nearest(spot.x - room.left, spot.y - room.top, room.width, room.height)
