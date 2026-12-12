package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize

/**
 * The parts of [line] that lie on a page's picture [room] in size: the line as it is when it never
 * leaves the picture, and otherwise each stretch of it from where it comes onto the picture to
 * where it goes off. A pen that runs off the side of a page and on beside it must not leave a
 * line down the page's edge.
 */
internal fun partsInside(line: DrawnLine, room: IntSize): List<DrawnLine> {
    val spots = line.spots.mapIndexed { index, at -> Spot(at, line.pressures.getOrNull(index)) }
    val parts = mutableListOf<MutableList<Spot>>()
    spots.firstOrNull()?.takeIf { room.holds(it.at) }?.let { parts += mutableListOf(it) }
    spots.zipWithNext().forEach { (from, to) -> step(from, to, room, parts) }
    // A stretch of one spot is a line only when that spot is all there was: a mere touch.
    return parts.filter { it.size > 1 || spots.size == 1 }
        .map { part -> DrawnLine(part.map { it.at }, part.mapNotNull { it.pressure }) }
}

/** A spot of a line, and how hard the pen pressed there if it told. */
private class Spot(val at: Offset, val pressure: Float?)

private fun IntSize.holds(at: Offset): Boolean = at.x in 0f..width.toFloat() && at.y in 0f..height.toFloat()

/** One step of the line: it goes on within the picture, goes off it, comes onto it, or passes outside. */
private fun step(from: Spot, to: Spot, room: IntSize, parts: MutableList<MutableList<Spot>>) {
    val wasOn = room.holds(from.at)
    val isOn = room.holds(to.at)
    when {
        wasOn && isOn -> parts.last() += to
        wasOn -> parts.last() += atEdge(from, to, room)
        isOn -> parts += mutableListOf(atEdge(to, from, room), to)
    }
}

/** Where the way from a spot [on] the picture to one [off] it meets the picture's edge. */
private fun atEdge(on: Spot, off: Spot, room: IntSize): Spot {
    val across = shareTo(on.at.x, off.at.x, room.width.toFloat())
    val down = shareTo(on.at.y, off.at.y, room.height.toFloat())
    val along = minOf(across, down)
    val at = Offset(on.at.x + (off.at.x - on.at.x) * along, on.at.y + (off.at.y - on.at.y) * along)
    val pressed = off.pressure?.let { there -> on.pressure?.let { here -> here + (there - here) * along } }
    return Spot(at, pressed)
}

/**
 * How much of the way [from] one number [to] another is gone when the nearer end of the run from
 * 0 to [most] is met: all of it when the way ends within the run.
 */
private fun shareTo(from: Float, to: Float, most: Float): Float = when {
    to < 0f -> from / (from - to)
    to > most -> (most - from) / (to - from)
    else -> 1f
}
