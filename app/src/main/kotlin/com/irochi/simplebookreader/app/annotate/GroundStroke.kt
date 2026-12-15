package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.Stroke

/**
 * A stroke put together again on the ground from the stretches the pages keep of it. [runs] is
 * where it runs there: one line where its stretches meet, and more than one only where it was
 * broken, as by an eraser. It is drawn as [like] is, as thick as on the page [home], [grown] times.
 */
internal class GroundStroke(val runs: List<DrawnLine>, val like: Stroke, val home: Lot, val grown: Float = 1f) {
    /** A stroke that is a mere spot stays one, wherever it comes to lie. */
    val isSpot: Boolean
        get() = runs.size == 1 && runs.single().spots.let { spots -> spots.all { spots.first().meets(it) } }

    /** The same stroke with every spot of it where [place] puts it, and [grown] times as thick. */
    fun changed(grown: Float, place: (Offset) -> Offset): GroundStroke =
        GroundStroke(runs.map { DrawnLine(it.spots.map(place), it.pressures) }, like, home, grown)
}

/**
 * The lines among [annotations] as the strokes they are stretches of, each put together on the
 * ground, in the order they come in; null when one of them lies on a page that is not on the screen.
 */
internal fun Ground.strokesOf(annotations: List<PageAnnotation>): List<GroundStroke>? {
    val lines = annotations.filterIsInstance<PageAnnotation.Ink>()
    // The stretches of one stroke bear one name; a line without one is all of its stroke.
    val strokes = lines.withIndex().groupBy({ (index, line) -> line.stroke.whole ?: index }, { it.value }).values
    val put = strokes.mapNotNull(::strokeOf)
    return put.takeIf { it.size == strokes.size }
}

private fun Ground.strokeOf(stretches: List<PageAnnotation.Ink>): GroundStroke? {
    val laid = stretches.mapNotNull { line -> lotOf(line.page)?.let { lot -> Stretch.of(line.stroke, lot) } }
    val home = laid.firstOrNull()?.from
    return if (home == null || laid.size < stretches.size) {
        null
    } else {
        GroundStroke(reunited(laid).map { it.line }, stretches.first().stroke, home)
    }
}

/**
 * What the pages keep of [stroke] where it lies now: on each page the stretches of it that lie on
 * that page's picture, as lines of that page. When that is more than one line they bear one name,
 * the stroke's own or the one [named] gives; a stroke that is one line again needs none.
 */
internal fun Ground.cut(stroke: GroundStroke, named: () -> String): List<PageAnnotation.Ink> {
    val kept = lots.flatMap { lot -> stroke.runs.flatMap { lot.stretchesOf(it, stroke) } }
    val whole = if (kept.size > 1) stroke.like.whole ?: named() else null
    return kept.map { it.copy(stroke = it.stroke.copy(whole = whole)) }
}

/** The stretches of [run], a line of [stroke], that lie on this page's picture. */
private fun Lot.stretchesOf(run: DrawnLine, stroke: GroundStroke): List<PageAnnotation.Ink> {
    val seen = DrawnLine(run.spots.map(::inPicture), run.pressures)
    // A line's thickness is kept as a share of its page's width: on a page of another width it is another share.
    val width = stroke.like.widthOfPage * stroke.grown * (stroke.home.pageWidth / pageWidth)
    return partsInside(seen, size).mapNotNull { tidied(it, stroke.isSpot) }.map { part ->
        val line = stroke.like.copy(points = part.spots.map(::onPage), pressures = part.pressures, widthOfPage = width)
        PageAnnotation.Ink(page, line)
    }
}

/**
 * [part] with every spot said once: where a line is cut at a page's edge the spot on the edge may
 * have been said twice. A part that is then a single spot is no line, and null, unless the stroke
 * it is a part of is itself a [spot].
 */
private fun tidied(part: DrawnLine, spot: Boolean): DrawnLine? {
    val pressed = part.pressures.size == part.spots.size
    val said = part.spots.indices.filter { it == 0 || !part.spots[it].meets(part.spots[it - 1]) }
    val tidy = DrawnLine(said.map { part.spots[it] }, if (pressed) said.map { part.pressures[it] } else emptyList())
    return if (spot) part else tidy.takeIf { it.spots.size > 1 }
}

/** A line of a stroke on the ground, and the pages its first and its last spot lie on. */
private class Stretch(val line: DrawnLine, val from: Lot, val to: Lot) {
    companion object {
        fun of(stroke: Stroke, lot: Lot) =
            Stretch(DrawnLine(stroke.points.map(lot::onGround), stroke.pressures), lot, lot)
    }
}

/** One run ending where another begins, or near enough: there the stroke went from one page onto the next. */
private class Meeting(val first: Stretch, val then: Stretch) {
    val apart: Float = (then.line.spots.first() - first.line.spots.last()).getDistance()

    /**
     * Whether the two are one line. Pages that touch share the spot. Across a gap between pages
     * the stroke lost what lay in the gap, and the two ends are as far apart as the gap is wide,
     * or further when the stroke crossed it at a slant.
     */
    val joins: Boolean get() = apart <= gapBetween(first.to, then.from) * SLANT + NEAR

    /** The two as one line. The spot they share is said once. */
    fun joined(): Stretch {
        val rest = if (apart <= SAME) 1 else 0
        val pressed = listOf(first, then).all { it.line.pressures.size == it.line.spots.size }
        val pressures = if (pressed) first.line.pressures + then.line.pressures.drop(rest) else emptyList()
        return Stretch(DrawnLine(first.line.spots + then.line.spots.drop(rest), pressures), first.from, then.to)
    }
}

/** [runs] with every two that meet made one, the nearest first, until none meet any more. */
private tailrec fun reunited(runs: List<Stretch>): List<Stretch> {
    val meetings = runs.flatMap { first -> runs.filter { it !== first }.map { Meeting(first, it) } }
    val nearest = meetings.filter { it.joins }.minByOrNull { it.apart } ?: return runs
    return reunited(runs.filter { it !== nearest.first && it !== nearest.then } + nearest.joined())
}

/** How far apart the pictures of two pages lie on the ground: nothing when they touch or are one page. */
private fun gapBetween(one: Lot, other: Lot): Float {
    val across = maxOf(other.picture.left - one.picture.right, one.picture.left - other.picture.right, 0f)
    val down = maxOf(other.picture.top - one.picture.bottom, one.picture.top - other.picture.bottom, 0f)
    return Offset(across, down).getDistance()
}

/** Whether two spots are the same spot, as near as makes no difference on any screen. */
private fun Offset.meets(other: Offset): Boolean = (this - other).getDistance() <= SAME

private const val SAME = 0.01f

/** How many times the width of a gap a stroke that crossed it at a slant may have run in it. */
private const val SLANT = 4f

/** How far apart, in pixels, two ends that were cut at one edge may be found. */
private const val NEAR = 1.5f
