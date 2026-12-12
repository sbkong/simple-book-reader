package com.irochi.simplebookreader.domain.annotation

import kotlin.math.hypot

/**
 * The kind of line a ballpoint or a pencil draws: one thickness all along, swelling with how hard
 * the pen presses, or broken into dashes or dots.
 */
enum class PenLine {
    FIXED, VARIABLE, DASHED, DOTTED;

    /** Dashes and dots: a line drawn in pieces. */
    val broken: Boolean get() = this == DASHED || this == DOTTED
}

/**
 * The line in the pieces it is drawn as: itself when it is whole, and otherwise its dashes or
 * dots, each as long and as far from the next as suits the line's thickness. [pageAspect] is the
 * page's width divided by its height, so that a dash is as long down the page as across it.
 */
fun Stroke.pieces(pageAspect: Float): List<List<PagePoint>> {
    val (drawn, left) = RHYTHMS[dash] ?: return listOf(points)
    val walk = Walk(widthOfPage * drawn, widthOfPage * left, points.first())
    points.zipWithNext().forEach { (from, to) -> walk.along(from, to, pageAspect) }
    return walk.pieces
}

/** Going along a line, drawing so far and leaving out so far in turn. Distances are fractions of the page's width. */
private class Walk(private val drawn: Float, private val leftOut: Float, start: PagePoint) {
    val pieces = mutableListOf(mutableListOf(start))
    private var drawing = true
    private var toGo = drawn

    fun along(from: PagePoint, to: PagePoint, pageAspect: Float) {
        var at = from
        var ahead = hypot(to.x - from.x, (to.y - from.y) / pageAspect)
        while (ahead > toGo) {
            at = PagePoint(at.x + (to.x - at.x) * toGo / ahead, at.y + (to.y - at.y) * toGo / ahead)
            ahead -= toGo
            turn(at)
        }
        toGo -= ahead
        if (drawing) pieces.last() += to
    }

    /** A piece ends at [at], or the next one begins there. */
    private fun turn(at: PagePoint) {
        if (drawing) pieces.last() += at else pieces += mutableListOf(at)
        drawing = !drawing
        toGo = if (drawing) drawn else leftOut
    }
}

/** How much of each kind of broken line is drawn and how much left out, in thicknesses of the line. */
private val RHYTHMS = mapOf(
    PenLine.DASHED to (DASH to DASH_GAP),
    PenLine.DOTTED to (DOT to DOT_GAP),
)

private const val DASH = 4f
private const val DASH_GAP = 3f

/** A dot is a piece hardly longer than a point; its round ends make it as wide as the line. */
private const val DOT = 0.1f
private const val DOT_GAP = 2.4f
