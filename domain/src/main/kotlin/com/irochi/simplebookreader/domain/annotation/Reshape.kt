package com.irochi.simplebookreader.domain.annotation

/**
 * A rectangle on a page as fractions of its width and height. Unlike the bounds of content it may
 * be flat: a single level line has a box with no height.
 */
data class PageBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun holds(point: PagePoint): Boolean = point.x in left..right && point.y in top..bottom

    /**
     * How far the box can go when asked to move by [dx] and [dy] without any of it leaving the page.
     */
    fun shiftWithin(dx: Float, dy: Float): Shift = Shift(dx.coerceIn(-left, 1f - right), dy.coerceIn(-top, 1f - bottom))

    /**
     * How much the box can grow or shrink about [anchor], which stays where it is, when asked for
     * [factor]: never so large that it leaves the page, and never smaller than a tenth.
     */
    fun scaleWithin(anchor: PagePoint, factor: Float): Float {
        val room = listOf(
            roomFor(anchor.x, left), roomFor(anchor.x, right), roomFor(anchor.y, top), roomFor(anchor.y, bottom),
        ).min()
        return factor.coerceIn(SMALLEST, maxOf(SMALLEST, room))
    }

    /** How many times its distance from [anchor] the [edge] can be taken before it reaches the page's edge. */
    private fun roomFor(anchor: Float, edge: Float): Float = when {
        edge > anchor -> (1f - anchor) / (edge - anchor)
        edge < anchor -> anchor / (anchor - edge)
        else -> Float.MAX_VALUE
    }

    private companion object {
        const val SMALLEST = 0.1f
    }
}

/** A move across and down the page, in fractions of its width and height. */
data class Shift(val dx: Float, val dy: Float)

/** The smallest box around the lines among [annotations]; null when there is no line among them. */
fun boxAround(annotations: List<PageAnnotation>): PageBox? {
    val points = annotations.filterIsInstance<PageAnnotation.Ink>().flatMap { it.stroke.points }
    val across = points.map { it.x }
    val down = points.map { it.y }
    return if (points.isEmpty()) null else PageBox(across.min(), down.min(), across.max(), down.max())
}

/** The line moved; anything that is not a line stays. A point that would leave the page stops at its edge. */
fun PageAnnotation.moved(by: Shift): PageAnnotation = reshaped { PagePoint(onPage(it.x + by.dx), onPage(it.y + by.dy)) }

/**
 * The line [factor] times as large, measured from [anchor], and as much thicker or thinner, so
 * that it looks the same only larger or smaller.
 */
fun PageAnnotation.scaled(factor: Float, anchor: PagePoint): PageAnnotation {
    val grown = reshaped {
        PagePoint(onPage(anchor.x + (it.x - anchor.x) * factor), onPage(anchor.y + (it.y - anchor.y) * factor))
    }
    return if (grown is PageAnnotation.Ink) {
        grown.copy(stroke = grown.stroke.copy(widthOfPage = grown.stroke.widthOfPage * factor))
    } else {
        grown
    }
}

/** The line in [color], as strong as it was; anything else stays. */
fun PageAnnotation.recoloured(color: InkColor): PageAnnotation =
    if (this is PageAnnotation.Ink) copy(stroke = stroke.recoloured(color)) else this

/** The line as thick as [width] makes a line of its kind; anything else stays. */
fun PageAnnotation.lineWidth(width: PenWidth): PageAnnotation =
    if (this is PageAnnotation.Ink) copy(stroke = stroke.copy(widthOfPage = Pens.widthOf(stroke.kind, width))) else this

private fun PageAnnotation.reshaped(place: (PagePoint) -> PagePoint): PageAnnotation =
    if (this is PageAnnotation.Ink) copy(stroke = stroke.copy(points = stroke.points.map(place))) else this

private fun onPage(value: Float): Float = value.coerceIn(0f, 1f)
