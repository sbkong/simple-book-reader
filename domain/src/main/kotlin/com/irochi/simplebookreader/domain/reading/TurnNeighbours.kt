package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount

/** The first page of the view one turn toward [side] from the view at [anchor], or null at that end of the book. */
fun anchorToward(side: Side, anchor: PageIndex, pageCount: PageCount, layout: ReadingLayout): PageIndex? {
    val from = anchorOf(anchor, pageCount, layout.mode)
    val goingOn = side == layout.direction.forwardSide
    val to = if (goingOn) nextAnchor(from, pageCount, layout.mode) else previousAnchor(from, pageCount, layout.mode)
    return to.takeIf { it != from }
}

/**
 * The side a single turn from the view at [from] goes toward to reach the view at [to]; null when
 * the two are not one turn apart, as after a jump through the book.
 */
fun sideOfTurn(from: PageIndex, to: PageIndex, pageCount: PageCount, layout: ReadingLayout): Side? =
    Side.entries.firstOrNull { anchorToward(it, from, pageCount, layout) == to }
