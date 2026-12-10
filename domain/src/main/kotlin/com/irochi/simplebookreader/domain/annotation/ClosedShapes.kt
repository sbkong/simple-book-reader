package com.irochi.simplebookreader.domain.annotation

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A line that hugs an oval is one. Else it is a shape with three or four corners if that is what
 * it has, and still an oval if it is at least roughly round.
 */
internal fun closedShape(line: List<Flat>): List<Flat>? {
    val unround = unroundness(line)
    val cornered = if (unround <= SURELY_ROUND) null else cornered(line)
    return cornered ?: if (unround <= ROUND_ENOUGH) oval(FlatBox(line)) else null
}

/** How far, on average, the line strays from the oval that fills its box; 0 is a perfect oval. */
private fun unroundness(line: List<Flat>): Float {
    val box = FlatBox(line)
    val halfWide = (box.right - box.left) / 2
    val halfTall = (box.bottom - box.top) / 2
    if (halfWide <= 0f || halfTall <= 0f) return Float.MAX_VALUE
    val astray = line.map { abs(hypot((it.x - box.middle.x) / halfWide, (it.y - box.middle.y) / halfTall) - 1f) }
    return astray.average().toFloat()
}

/** The oval that fills the box, as a circle when the box is nearly square. */
private fun oval(box: FlatBox): List<Flat> {
    val wide = (box.right - box.left) / 2
    val tall = (box.bottom - box.top) / 2
    val circle = abs(wide - tall) <= maxOf(wide, tall) * NEARLY_SQUARE
    val across = if (circle) (wide + tall) / 2 else wide
    val down = if (circle) (wide + tall) / 2 else tall
    return (0..ROUND_STEPS).map { step ->
        val turn = 2 * PI * step / ROUND_STEPS
        Flat(box.middle.x + across * cos(turn).toFloat(), box.middle.y + down * sin(turn).toFloat())
    }
}

/** The triangle or four-sided shape the line turns its corners at; null when it has another number of corners. */
private fun cornered(line: List<Flat>): List<Flat>? {
    val box = FlatBox(line)
    val turns = corners(line, box.across * CORNER_ROOM)
    val shape = when (turns.size) {
        TRIANGLE -> turns
        FOUR_SIDED -> if (isUpright(turns, box)) box.corners else turns
        else -> null
    }
    return shape?.let { it + it.first() }
}

/** Upright: each corner sits near a different corner of the box. */
private fun isUpright(turns: List<Flat>, box: FlatBox): Boolean {
    val nearest = turns.map { turn -> box.corners.indexOfFirst { it.to(turn) <= box.across * NEAR_CORNER } }
    return nearest.none { it < 0 } && nearest.distinct().size == turns.size
}

/**
 * Where a closed line turns: the points left when every stretch that stays within [room] of a
 * straight run is taken as that run. Where the pen began is not a corner unless the line turns there.
 */
private fun corners(line: List<Flat>, room: Float): List<Flat> {
    val kept = runs(line, room).dropLast(1)
    return kept.filterIndexed { index, spot ->
        val before = kept[(index + kept.size - 1) % kept.size]
        val after = kept[(index + 1) % kept.size]
        kept.size <= 2 || offLine(spot, before, after) > room
    }
}

/**
 * The line as a few straight runs: its ends, and between them each point that lies further than
 * [room] from the run.
 */
private fun runs(line: List<Flat>, room: Float): List<Flat> {
    val furthest = (1 until line.size - 1).maxByOrNull { offLine(line[it], line.first(), line.last()) }
    val turnsThere = furthest != null && offLine(line[furthest], line.first(), line.last()) > room
    return if (furthest == null || !turnsThere) {
        listOf(line.first(), line.last())
    } else {
        runs(line.subList(0, furthest + 1), room).dropLast(1) + runs(line.subList(furthest, line.size), room)
    }
}

private const val SURELY_ROUND = 0.075f
private const val ROUND_ENOUGH = 0.13f
private const val NEARLY_SQUARE = 0.15f
private const val ROUND_STEPS = 48
private const val CORNER_ROOM = 0.07f
private const val NEAR_CORNER = 0.22f
private const val TRIANGLE = 3
private const val FOUR_SIDED = 4
