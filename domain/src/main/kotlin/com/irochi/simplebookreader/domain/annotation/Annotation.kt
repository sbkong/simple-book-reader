package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlin.math.abs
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

/** The three sorts of tool that draw lines. Each keeps its own settings. */
enum class LineFamily { PEN, MARKER, TAPE }

/**
 * What a line was drawn with.
 *
 * Five pens: the fountain pen ([PEN]) swells and thins with how hard it is pressed; the
 * calligraphy pen is broad going one way and fine going the other, like a slanted nib; the
 * ballpoint is one thickness; the pencil is light and a little uneven; the brush swells a great
 * deal with pressure. Two highlighters: one with square ends and a marker with round ends. And a
 * tape, a broad band laid over something to cover it: it covers while its colour is solid, and
 * shows what is under it once it has been made see-through.
 */
enum class PenKind(val family: LineFamily) {
    PEN(LineFamily.PEN),
    CALLIGRAPHY(LineFamily.PEN),
    BALLPOINT(LineFamily.PEN),
    PENCIL(LineFamily.PEN),
    BRUSH(LineFamily.PEN),
    HIGHLIGHTER(LineFamily.MARKER),
    MARKER(LineFamily.MARKER),
    TAPE(LineFamily.TAPE),
    ;

    /** Whether the reader chooses what kind of line this pen draws: the ballpoint and the pencil. */
    val lined: Boolean get() = this == BALLPOINT || this == PENCIL

    companion object {
        fun of(family: LineFamily): List<PenKind> = entries.filter { it.family == family }
    }
}

/** What is printed on a tape. Each has a ground colour and a colour its marks are drawn in. */
enum class TapePattern(val ground: Int, val marks: Int) {
    CROSSES(0xFFC8E6F0.toInt(), 0xFF3B4A7A.toInt()),
    STRIPES(0xFFFFF3C4.toInt(), 0xFF2F3E6E.toInt()),
    CHECKS(0xFFD6CFF0.toInt(), 0xFF7FC8B8.toInt()),
    DOTS(0xFFC4756A.toInt(), 0xFFFFFFFF.toInt()),
    GRID(0xFFFFD3DC.toInt(), 0xFFF2E38A.toInt()),
    BARS(0xFF3F6FC4.toInt(), 0xFFFFFFFF.toInt()),
    HEARTS(0xFF46508A.toInt(), 0xFFF08CC0.toInt()),
    WAVES(0xFF6A3D8F.toInt(), 0xFFF08CC0.toInt()),
    ARCHES(0xFF1F6B4F.toInt(), 0xFFF2C744.toInt()),
}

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
    /** What is printed on the line when it is a tape with a pattern; null for everything else. */
    val pattern: TapePattern? = null,
    /** Dashes or dots when the line is drawn broken; null for a whole line. */
    val dash: PenLine? = null,
    /**
     * What the reader drew in one go and this line is a stretch of, when that ran over more than
     * one page: every stretch of it bears the same name. Null for a line that is all of its stroke.
     * One stroke is one thing to the reader, on however many pages it lies.
     */
    val whole: String? = null,
) {
    init {
        require(points.isNotEmpty()) { "A stroke has at least one point" }
        require(widthOfPage > 0f) { "A stroke has a thickness: $widthOfPage" }
        require(dash == null || dash.broken) { "A stroke is broken into dashes or dots: $dash" }
        checkPressures(pressures, points.size)
    }

    /**
     * The line's thickness at each point, as a fraction of the page's width. A medium press gives
     * [widthOfPage]; the lightest touch gives a line well under half as thick and the hardest
     * press one about half as thick again.
     */
    val widths: List<Float>
        get() = when {
            kind == PenKind.CALLIGRAPHY -> slantWeights(points).map { widthOfPage * it }
            pressures.isEmpty() -> points.map { widthOfPage }
            else -> pressures.map { widthOfPage * weightOf(kind, it) }
        }

    /** Whether the line is thicker in some places than in others. */
    val variesInWidth: Boolean get() = widths.distinct().size > 1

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

/**
 * How much thicker or thinner than usual a line is at a given pressure. A brush answers to
 * pressure far more than a fountain pen does, a pencil hardly at all, and the others not at all.
 */
private fun weightOf(kind: PenKind, pressure: Float): Float {
    val (lightest, heaviest) = WEIGHTS[kind] ?: STEADY
    return lightest + pressure * (heaviest - lightest)
}

private val STEADY = 1f to 1f
private val WEIGHTS = mapOf(
    PenKind.PEN to (PEN_LIGHTEST to PEN_HEAVIEST),
    PenKind.BRUSH to (BRUSH_LIGHTEST to BRUSH_HEAVIEST),
    PenKind.PENCIL to (PENCIL_LIGHTEST to PENCIL_HEAVIEST),
    PenKind.BALLPOINT to (BALLPOINT_LIGHTEST to BALLPOINT_HEAVIEST),
)
private const val PEN_LIGHTEST = 0.4f
private const val PEN_HEAVIEST = 1.6f
private const val BRUSH_LIGHTEST = 0.15f
private const val BRUSH_HEAVIEST = 2.4f
private const val BALLPOINT_LIGHTEST = 0.7f
private const val BALLPOINT_HEAVIEST = 1.3f
private const val PENCIL_LIGHTEST = 0.8f
private const val PENCIL_HEAVIEST = 1.15f

/**
 * How broad a slanted nib draws at each point: broadest going down to the right or up to the
 * left, finest going the other way across, and in between along and down the page.
 */
private fun slantWeights(points: List<PagePoint>): List<Float> = points.indices.map { index ->
    val from = points[maxOf(index - 1, 0)]
    val to = points[minOf(index + 1, points.lastIndex)]
    val length = hypot(to.x - from.x, to.y - from.y)
    val across = if (length == 0f) LEVEL else abs((to.x - from.x) + (to.y - from.y)) / (length * ROOT_TWO)
    FINEST + across * (BROADEST - FINEST)
}

private const val FINEST = 0.25f
private const val BROADEST = 1.5f
private const val ROOT_TWO = 1.4142135f

/** A nib that is not moving draws as it does going straight along the page. */
private const val LEVEL = 0.7071f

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
internal const val NOTE_SHEET = 0.04f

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

/** These lines as the stretches of one stroke named [whole]; anything that is no drawn line stays as it is. */
fun List<PageAnnotation>.asOneStroke(whole: String): List<PageAnnotation> =
    map { if (it is PageAnnotation.Ink) it.copy(stroke = it.stroke.copy(whole = whole)) else it }

/**
 * The other stretches, among [all], of the stroke this line is a stretch of: none for a line that
 * is all of its stroke.
 */
fun PageAnnotation.otherStretchesAmong(all: List<PageAnnotation>): List<PageAnnotation> {
    val whole = strokeName ?: return emptyList()
    return all.filter { it != this && it.strokeName == whole }
}

/** The name of the stroke a drawn line is a stretch of; null for anything else. */
private val PageAnnotation.strokeName: String? get() = (this as? PageAnnotation.Ink)?.stroke?.whole
