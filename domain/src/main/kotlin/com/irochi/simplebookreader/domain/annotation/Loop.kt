package com.irochi.simplebookreader.domain.annotation

/**
 * A closed loop on a page, drawn to pick the lines inside it. The last corner joins the first.
 */
class Loop(private val corners: List<PagePoint>) {
    /** Whether the point is inside. A loop that crosses itself holds what an odd number of its turns enclose. */
    fun holds(point: PagePoint): Boolean {
        val sides = corners.zip(corners.drop(1) + corners.take(1))
        return sides.count { (from, to) -> crosses(from, to, point) } % 2 == 1
    }

    /**
     * Whether the loop picks the annotation. Only lines are picked: all of the line must be inside,
     * or with [partly] any part of it.
     */
    fun picks(annotation: PageAnnotation, partly: Boolean): Boolean {
        val points = (annotation as? PageAnnotation.Ink)?.stroke?.points.orEmpty()
        return points.isNotEmpty() && if (partly) points.any(::holds) else points.all(::holds)
    }

    /** Whether a level line running right from [point] crosses the side between the two corners. */
    private fun crosses(from: PagePoint, to: PagePoint, point: PagePoint): Boolean {
        val spans = (from.y > point.y) != (to.y > point.y)
        return spans && point.x < from.x + (to.x - from.x) * (point.y - from.y) / (to.y - from.y)
    }

    companion object {
        /** The rectangle dragged out from one corner to the opposite one. */
        fun box(from: PagePoint, to: PagePoint): Loop =
            Loop(listOf(from, PagePoint(to.x, from.y), to, PagePoint(from.x, to.y)))
    }
}
