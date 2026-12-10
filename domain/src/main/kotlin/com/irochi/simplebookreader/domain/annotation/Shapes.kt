package com.irochi.simplebookreader.domain.annotation


/**
 * The two ends of a line that was drawn nearly straight, or null when it was not. [pageAspect] is
 * the page's width divided by its height.
 */
fun straightLine(points: List<PagePoint>, pageAspect: Float): List<PagePoint>? =
    if (isStraight(flat(points, pageAspect))) listOf(points.first(), points.last()) else null

/**
 * The neat shape a line was drawn as: a straight line, a circle or an oval, a triangle, or a
 * four-sided shape, which is set upright when it was drawn nearly so. Null when it is none of
 * these, as handwriting is not. The shape is a line through the points returned; a closed shape
 * ends where it began.
 */
fun neatShape(points: List<PagePoint>, pageAspect: Float): List<PagePoint>? {
    val drawn = flat(points, pageAspect)
    val shape = when {
        isStraight(drawn) -> listOf(drawn.first(), drawn.last())
        isClosed(drawn) -> closedShape(drawn)
        else -> null
    }
    return shape?.map { PagePoint(it.x.coerceIn(0f, 1f), (it.y * pageAspect).coerceIn(0f, 1f)) }
}

private fun flat(points: List<PagePoint>, pageAspect: Float): List<Flat> = points.map { Flat(it.x, it.y / pageAspect) }

/** Straight: hardly longer than the way from end to end, and never far to the side of it. */
private fun isStraight(line: List<Flat>): Boolean {
    val reach = line.first().to(line.last())
    val wander = line.maxOf { offLine(it, line.first(), line.last()) }
    val direct = lengthOf(line) <= reach * LONGEST_STRAIGHT
    return line.size >= 2 && reach > 0f && direct && wander <= reach * WIDEST_STRAIGHT
}

/** Closed: it ends near where it began, having gone round something. */
private fun isClosed(line: List<Flat>): Boolean {
    val across = FlatBox(line).across
    val meets = line.first().to(line.last()) <= across * WIDEST_GAP
    return line.size >= FEWEST && meets && lengthOf(line) >= across * SHORTEST_ROUND
}

private const val FEWEST = 8
private const val LONGEST_STRAIGHT = 1.1f
private const val WIDEST_STRAIGHT = 0.06f
private const val WIDEST_GAP = 0.25f
private const val SHORTEST_ROUND = 1.8f
