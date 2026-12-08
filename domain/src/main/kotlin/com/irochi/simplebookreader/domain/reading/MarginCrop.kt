package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount

/** A rectangle on a page as fractions of its width and height, measured from the top-left corner. */
data class ContentBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    init {
        require(left >= 0f && top >= 0f && right <= 1f && bottom <= 1f) { "Bounds must lie on the page: $this" }
        require(left < right && top < bottom) { "Bounds cannot be empty: $this" }
    }

    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun union(other: ContentBounds) = ContentBounds(
        minOf(left, other.left),
        minOf(top, other.top),
        maxOf(right, other.right),
        maxOf(bottom, other.bottom),
    )

    /** Adds [margin] (a fraction of the page) on every side, stopping at the page edges. */
    fun padded(margin: Float) = ContentBounds(
        (left - margin).coerceAtLeast(0f),
        (top - margin).coerceAtLeast(0f),
        (right + margin).coerceAtMost(1f),
        (bottom + margin).coerceAtMost(1f),
    )

    /** The same centre, grown to at least the given size and shifted to stay on the page. */
    internal fun grownTo(minWidth: Float, minHeight: Float): ContentBounds {
        val (newLeft, newRight) = grow(left, right, minWidth)
        val (newTop, newBottom) = grow(top, bottom, minHeight)
        return ContentBounds(newLeft, newTop, newRight, newBottom)
    }

    companion object {
        val WHOLE_PAGE = ContentBounds(0f, 0f, 1f, 1f)

        private fun grow(start: Float, end: Float, minSize: Float): Pair<Float, Float> {
            val size = maxOf(end - start, minSize).coerceAtMost(1f)
            val centred = (start + end - size) / 2
            val shifted = centred.coerceIn(0f, 1f - size)
            return shifted to shifted + size
        }
    }
}

/**
 * Where to crop each page of a book. Left and right pages of a book have their text in different
 * places, so each side has its own body area; [cropFor] widens it for a page whose content goes beyond.
 */
class CropPlan internal constructor(private val bodies: Map<Int, ContentBounds>) {
    /** [own] is what was measured on this very page, or null when the page is blank. */
    fun cropFor(page: PageIndex, own: ContentBounds?): ContentBounds {
        val body = bodies[page.value % 2]
        return when {
            body == null -> own ?: ContentBounds.WHOLE_PAGE
            own == null -> body
            else -> body.union(own)
        }
    }
}

/** Builds the plan from the content measured on some of the book's pages (null for a blank page). */
fun cropPlan(measured: Map<PageIndex, ContentBounds?>): CropPlan {
    val bodies = measured.entries
        .groupBy({ it.key.value % 2 }, { it.value })
        .mapNotNull { (side, bounds) -> typicalBounds(bounds.filterNotNull())?.let { side to it } }
        .toMap()
    val width = bodies.values.maxOfOrNull { it.width } ?: 0f
    val height = bodies.values.maxOfOrNull { it.height } ?: 0f
    // Facing pages get the same crop size so their text is drawn at the same scale.
    return CropPlan(bodies.mapValues { it.value.grownTo(width, height) })
}

/** The pages worth measuring to plan a crop: all of a short book, an even spread of a long one. */
fun pagesToMeasure(pageCount: PageCount, limit: Int): List<PageIndex> {
    val count = pageCount.value
    if (count <= limit) return (0 until count).map(::PageIndex)
    return (0 until limit).map { PageIndex((it.toLong() * count / limit).toInt()) }
}

/** The area that holds the content of nearly every page, ignoring the tenth that reaches furthest on each edge. */
private fun typicalBounds(all: List<ContentBounds>): ContentBounds? {
    if (all.isEmpty()) return null
    val skipped = all.size / OUTLIER_DIVISOR
    return ContentBounds(
        left = all.map { it.left }.sorted()[skipped],
        top = all.map { it.top }.sorted()[skipped],
        right = all.map { it.right }.sortedDescending()[skipped],
        bottom = all.map { it.bottom }.sortedDescending()[skipped],
    )
}

private const val OUTLIER_DIVISOR = 10
