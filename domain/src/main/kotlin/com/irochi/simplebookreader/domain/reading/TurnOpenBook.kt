package com.irochi.simplebookreader.domain.reading

/**
 * Two facing pages give way to two more as in an open book: the page on the side being turned to
 * lifts and goes over the spine, and its other side comes down as the page across from it.
 *
 * A page standing alone, the cover or the last page, turns the same way with the place across
 * from it empty. At rest it lies in the middle of the screen, so the book moves over by half a
 * page while it turns: the spine starts at the edge of the lone page and ends in the middle, or
 * the other way round.
 */
internal fun openBook(turn: Turning): TurnLook {
    val firstHalf = turn.progress < HALF
    val (turningView, otherView) = facingPages(turn, firstHalf)
    val leaving = if (firstHalf) turningView else otherView
    val arriving = if (firstHalf) otherView else turningView
    val way = wayTheBookMoves(turn)
    return TurnLook(
        // A lone page being left is the one on the side turned to; a lone one arriving lies across from it.
        leaving.there(turn.pages.leaving, turn.toward).map { it.copy(moved = way * turn.progress) },
        arriving.there(turn.pages.arriving, turn.toward.other).map { it.copy(moved = -way * (1f - turn.progress)) },
        arrivingOnTop = !firstHalf,
    )
}

/**
 * Both views as two facing pages each, from left to right: first the one the turning page belongs
 * to, whose own side lifts in the first half and whose far side comes down in the second, then
 * the other, which lies under it.
 */
private fun facingPages(turn: Turning, firstHalf: Boolean): Pair<List<Sheet>, List<Sheet>> {
    val off = if (firstHalf) turn.progress / HALF else (1f - turn.progress) / HALF
    val hingedLeft = (turn.toward == Side.RIGHT) == firstHalf
    val turningPage = lifting(off, hinge = if (hingedLeft) 0f else 1f)
    val turningView = pair(turn.toward, firstHalf, turningPage, Sheet())
    return turningView to pair(turn.toward, firstHalf, under(off), Sheet(strength = 0f))
}

/**
 * How far, in widths of a page, a book with a page standing alone moves over while it turns, and
 * which way; two pages giving way to two do not move.
 */
private fun wayTheBookMoves(turn: Turning): Float = when {
    turn.pages == BOTH_OPEN -> 0f
    turn.toward == Side.RIGHT -> HALF
    else -> -HALF
}

/** Of two facing pages, those that are there: both, or with [count] 1 only the one on [side]. */
private fun List<Sheet>.there(count: Int, side: Side): List<Sheet> =
    if (count == size) this else listOf(if (side == Side.LEFT) first() else last())

/**
 * Two pages from left to right: [near] on the side being turned to in the first half, and across
 * from it in the second.
 */
private fun pair(toward: Side, firstHalf: Boolean, near: Sheet, far: Sheet): List<Sheet> =
    if ((toward == Side.RIGHT) == firstHalf) listOf(far, near) else listOf(near, far)

