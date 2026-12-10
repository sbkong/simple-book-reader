package com.irochi.simplebookreader.domain.annotation

import kotlin.math.abs
import kotlin.math.hypot

/** A spot measured the same way across and down, in fractions of the page's width. */
internal class Flat(val x: Float, val y: Float) {
    fun to(other: Flat): Float = hypot(other.x - x, other.y - y)
}

/** The box around a drawn line. */
internal class FlatBox(spots: List<Flat>) {
    val left = spots.minOf { it.x }
    val top = spots.minOf { it.y }
    val right = spots.maxOf { it.x }
    val bottom = spots.maxOf { it.y }
    val across = hypot(right - left, bottom - top)
    val middle = Flat((left + right) / 2, (top + bottom) / 2)
    val corners get() = listOf(Flat(left, top), Flat(right, top), Flat(right, bottom), Flat(left, bottom))
}

internal fun lengthOf(line: List<Flat>): Float = line.zipWithNext { from, to -> from.to(to) }.sum()

/** How far [spot] is from the straight line through the two ends. */
internal fun offLine(spot: Flat, from: Flat, to: Flat): Float {
    val length = from.to(to)
    val area = abs((to.x - from.x) * (from.y - spot.y) - (from.x - spot.x) * (to.y - from.y))
    return if (length == 0f) spot.to(from) else area / length
}
