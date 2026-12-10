package com.irochi.simplebookreader.domain.reading

/** What the reader's hand asks of pages that turn themselves. */
sealed interface PageAsk {
    /** A tap at a side: turn toward it. */
    data class Turn(val toward: Side) : PageAsk

    /** A finger dragging the pages has come this many pixels sideways; to the left is below 0. */
    data class Pulled(val by: Float) : PageAsk

    /** The finger lifted after dragging this far. */
    data class Released(val by: Float) : PageAsk

    companion object {
        /** The side a tap [x] pixels across an area [width] wide asks to turn toward: its outer thirds. */
        fun sideTappedAt(x: Float, width: Int): Side? = when {
            x < width / EDGE_SHARE -> Side.LEFT
            x > width - width / EDGE_SHARE -> Side.RIGHT
            else -> null
        }

        /** The side a drag of [by] pixels pulls pages in from; null when it is too short to mean a turn. */
        fun sidePulled(by: Float): Side? = when {
            by <= -SWIPE_PIXELS -> Side.RIGHT
            by >= SWIPE_PIXELS -> Side.LEFT
            else -> null
        }

        private const val EDGE_SHARE = 3f
        private const val SWIPE_PIXELS = 80f
    }
}

/** The other side. */
val Side.other: Side get() = if (this == Side.LEFT) Side.RIGHT else Side.LEFT

/**
 * How a book whose pages turn themselves lies open on screen: one page, or two [across] side by
 * side, and the side it goes on toward.
 */
data class OpenPages(val across: Int = 1, val forward: Side = Side.RIGHT)
