package com.irochi.simplebookreader.domain.annotation

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The eraser where it touches the page. [reach] is how far around [at] it rubs out, as a fraction
 * of the page's width; [pageAspect] is the page's width divided by its height. An eraser that
 * [cuts] takes out only the part of a drawn line it passes over; otherwise the whole line goes.
 */
data class Eraser(val at: PagePoint, val reach: Float, val pageAspect: Float, val cuts: Boolean)

/**
 * What is left of an annotation the eraser has touched. Only a drawn line can be cut into pieces;
 * marked text and notes go as a whole, and so does everything under an eraser that does not cut.
 */
fun PageAnnotation.leftBy(eraser: Eraser): List<PageAnnotation> {
    val line = (this as? PageAnnotation.Ink)?.takeIf { eraser.cuts } ?: return emptyList()
    return line.stroke.cutBy(eraser).map { PageAnnotation.Ink(page, it) }
}

/**
 * The pieces of the line that lie outside the eraser's reach, in the order they were drawn. Where
 * the eraser crosses the line between two of its points, the pieces end exactly at the edge of
 * its reach. A piece too short to be a line is dropped. A line the eraser misses comes back whole.
 */
fun Stroke.cutBy(eraser: Eraser): List<Stroke> {
    if (points.size == 1) return if (eraser.covers(points.first())) emptyList() else listOf(this)
    return runsOutside(eraser).filter { it.size >= 2 }.map { run ->
        copy(points = run.map(::pointAt), pressures = if (pressures.isEmpty()) pressures else run.map(::pressureAt))
    }
}

/** A place on a line: [share] of the way from its point number [from] to the next one. */
private class Along(val from: Int, val share: Float)

/** The stretches of the line outside the eraser's reach, each as the places it runs through. */
private fun Stroke.runsOutside(eraser: Eraser): List<List<Along>> {
    val runs = Runs()
    for (from in 0 until points.size - 1) {
        val rubbed = eraser.rubbedBetween(points[from], points[from + 1])
        if (rubbed == null) runs.goOn(from) else runs.breakAt(from, rubbed)
    }
    return runs.all()
}

/** Collects the stretches of a line the eraser leaves, going along the line from point to point. */
private class Runs {
    private val finished = mutableListOf<List<Along>>()
    private var run = mutableListOf<Along>()

    /** The way from point [from] to the next is untouched. */
    fun goOn(from: Int) {
        startAt(from)
        run += Along(from + 1, 0f)
    }

    /** The eraser rubs out [rubbed] of the way from point [from] to the next. */
    fun breakAt(from: Int, rubbed: ClosedFloatingPointRange<Float>) {
        if (rubbed.start > 0f) {
            startAt(from)
            run += Along(from, rubbed.start)
        }
        finish()
        if (rubbed.endInclusive < 1f) run += listOf(Along(from, rubbed.endInclusive), Along(from + 1, 0f))
    }

    fun all(): List<List<Along>> {
        finish()
        return finished
    }

    private fun startAt(from: Int) {
        if (run.isEmpty()) run += Along(from, 0f)
    }

    private fun finish() {
        if (run.isNotEmpty()) finished += run
        run = mutableListOf()
    }
}

private fun Stroke.pointAt(place: Along): PagePoint {
    val from = points[place.from]
    if (place.share == 0f) return from
    val to = points[place.from + 1]
    return PagePoint(from.x + (to.x - from.x) * place.share, from.y + (to.y - from.y) * place.share)
}

private fun Stroke.pressureAt(place: Along): Float {
    val from = pressures[place.from]
    return if (place.share == 0f) from else from + (pressures[place.from + 1] - from) * place.share
}

private fun Eraser.covers(point: PagePoint): Boolean {
    val dx = point.x - at.x
    val dy = (point.y - at.y) / pageAspect
    return dx * dx + dy * dy <= reach * reach
}

/**
 * The part of the way from [from] to [to] that lies within the eraser's reach, as shares of that
 * way from 0 to 1; null when the eraser does not reach it. Heights are converted to the same unit
 * as widths before measuring, so the reach is a circle on any page shape.
 */
private fun Eraser.rubbedBetween(from: PagePoint, to: PagePoint): ClosedFloatingPointRange<Float>? {
    val dx = to.x - from.x
    val dy = (to.y - from.y) / pageAspect
    val fx = from.x - at.x
    val fy = (from.y - at.y) / pageAspect
    // Where the way is exactly [reach] from the eraser: a * t * t + 2 * halfB * t + c = 0.
    val a = dx * dx + dy * dy
    val halfB = fx * dx + fy * dy
    val c = fx * fx + fy * fy - reach * reach
    // Two points in one spot have no way between them: it is rubbed out whole or not at all.
    return if (a == 0f) (0f..1f).takeIf { c <= 0f } else between(a, halfB, c)
}

/** The stretch between 0 and 1 where a * t * t + 2 * halfB * t + c is below zero, if there is one. */
private fun between(a: Float, halfB: Float, c: Float): ClosedFloatingPointRange<Float>? {
    val root = halfB * halfB - a * c
    if (root <= 0f) return null
    val enters = max((-halfB - sqrt(root)) / a, 0f)
    val leaves = min((-halfB + sqrt(root)) / a, 1f)
    return if (enters < leaves) enters..leaves else null
}

/**
 * The eraser took [gone] away. One that cuts leaves the pieces outside its reach. One that takes
 * whole lines takes the whole stroke: every other stretch of it goes too, on whatever page it
 * lies, in the same step. [joins] is as with [Drafts.rubbed].
 */
fun Drafts.rubbedBy(eraser: Eraser, gone: PageAnnotation, joins: Boolean): Drafts {
    val first = rubbed(gone, gone.leftBy(eraser), joins)
    if (eraser.cuts) return first
    return gone.otherStretchesAmong(pending).fold(first) { taken, stretch ->
        taken.rubbed(stretch, emptyList(), joins = true)
    }
}
