package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlin.math.hypot

/** A point on a page as fractions of its width and height, measured from the top-left corner. */
data class PagePoint(val x: Float, val y: Float) {
    init {
        require(x in 0f..1f && y in 0f..1f) { "A point must lie on the page: ($x, $y)" }
    }
}

/** A colour as alpha, red, green and blue packed into one number. */
@JvmInline
value class InkColor(val argb: Int)

/**
 * What a line was drawn with. A tape is a broad band laid over something to cover it: it covers
 * while its colour is solid, and shows what is under it once it has been made see-through.
 */
enum class PenKind { PEN, HIGHLIGHTER, TAPE }

/**
 * One line drawn without lifting the pen. [widthOfPage] is the line's thickness as a fraction of
 * the page's width, so it looks the same at any zoom. [pressures] says how hard the pen pressed at
 * each point, from 0 to 1; it is empty when the pen or finger does not tell, and the line then has
 * one thickness all along.
 */
data class Stroke(
    val points: List<PagePoint>,
    val color: InkColor,
    val widthOfPage: Float,
    val kind: PenKind,
    val pressures: List<Float> = emptyList(),
) {
    init {
        require(points.isNotEmpty()) { "A stroke has at least one point" }
        require(widthOfPage > 0f) { "A stroke has a thickness: $widthOfPage" }
        checkPressures(pressures, points.size)
    }

    /**
     * The line's thickness at each point, as a fraction of the page's width. A medium press gives
     * [widthOfPage]; the lightest touch gives a line well under half as thick and the hardest
     * press one about half as thick again.
     */
    val widths: List<Float>
        get() = if (pressures.isEmpty()) points.map { widthOfPage } else pressures.map { widthOfPage * weightOf(it) }

    /**
     * True when [at] is within [reach] of the line. Reach is a fraction of the page's width;
     * [pageAspect] is the page's width divided by its height, so distance is true on any page shape.
     */
    fun isHitBy(at: PagePoint, reach: Float, pageAspect: Float): Boolean {
        val ends = if (points.size == 1) listOf(points.first() to points.first()) else points.zipWithNext()
        return ends.any { (from, to) -> distanceToSegment(at, from, to, pageAspect) <= reach }
    }
}

private fun checkPressures(pressures: List<Float>, points: Int) {
    require(pressures.isEmpty() || pressures.size == points) {
        "Pressure is given for every point or for none: ${pressures.size} for $points points"
    }
    require(pressures.all { it in 0f..1f }) { "Pressure runs from 0 to 1" }
}

/** How much thicker or thinner than usual a line is at a given pressure. */
private fun weightOf(pressure: Float): Float = LIGHTEST + pressure * (HEAVIEST - LIGHTEST)

private const val LIGHTEST = 0.4f
private const val HEAVIEST = 1.6f

/** Something the reader put on a page. */
sealed interface PageAnnotation {
    val page: PageIndex

    /** A pen or highlighter line. */
    data class Ink(override val page: PageIndex, val stroke: Stroke) : PageAnnotation

    /** Text marked with a highlighter: the boxes around the marked words. */
    data class Highlight(
        override val page: PageIndex,
        val boxes: List<ContentBounds>,
        val color: InkColor,
    ) : PageAnnotation

    /** A written note pinned to a spot on the page. */
    data class Note(override val page: PageIndex, val at: PagePoint, val text: String) : PageAnnotation
}

/**
 * True when the eraser at [at] touches the annotation. [reach] is a fraction of the page's width and
 * [pageAspect] the page's width divided by its height.
 */
fun PageAnnotation.isHitBy(at: PagePoint, reach: Float, pageAspect: Float): Boolean {
    val within = Reach(reach, pageAspect)
    return when (this) {
        is PageAnnotation.Ink -> stroke.isHitBy(at, reach, pageAspect)
        is PageAnnotation.Highlight -> boxes.any { within.touches(at, Area(it.left, it.top, it.right, it.bottom)) }
        // A note is drawn as a small sheet below and to the right of its pin.
        is PageAnnotation.Note -> {
            val sheet = Area(this.at.x, this.at.y, this.at.x + NOTE_SHEET, this.at.y + NOTE_SHEET * pageAspect)
            within.touches(at, sheet)
        }
    }
}

/** A rectangle on the page that, unlike [ContentBounds], may run past the page's edge. */
private class Area(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** How far the eraser reaches sideways and, converted for the page's shape, up and down. */
private class Reach(private val across: Float, pageAspect: Float) {
    private val down: Float = across * pageAspect

    /** True when [at] is inside the area or within reach of it. */
    fun touches(at: PagePoint, area: Area): Boolean =
        at.x in (area.left - across)..(area.right + across) && at.y in (area.top - down)..(area.bottom + down)
}

/** About how wide a note's sheet is drawn, as a fraction of the page's width. */
private const val NOTE_SHEET = 0.04f

/** Distance from [point] to the segment, in fractions of the page's width. */
private fun distanceToSegment(point: PagePoint, from: PagePoint, to: PagePoint, pageAspect: Float): Float {
    // Heights are converted to the same unit as widths before measuring.
    val px = point.x
    val py = point.y / pageAspect
    val ax = from.x
    val ay = from.y / pageAspect
    val dx = to.x - ax
    val dy = to.y / pageAspect - ay
    val lengthSquared = dx * dx + dy * dy
    val along = if (lengthSquared == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0f, 1f)
    return hypot(px - (ax + along * dx), py - (ay + along * dy))
}
