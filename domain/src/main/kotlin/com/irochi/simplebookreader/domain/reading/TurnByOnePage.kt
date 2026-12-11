package com.irochi.simplebookreader.domain.reading

/**
 * Two pages side by side going on by one page: only one of them is new. The page both views show
 * moves over to the other place, and what differs between the effects is how the page beside it
 * goes and how the new one comes.
 *
 * Turning like a book, the page going folds up about its outer edge until it stands on edge, and
 * the one coming folds down about its own; the three stay edge to edge all the way. Sliding, all
 * three move over together, the outer ones fading as they leave and come. Fading, the outer ones
 * fade where they lie.
 */
internal fun byOnePage(turn: Turning): TurnLook {
    val way = if (turn.toward == Side.RIGHT) 1f else -1f
    val gone = turn.progress
    val staying = Sheet(moved = -way * gone)
    val hidden = Sheet(strength = 0f)
    val outerEdge = if (turn.toward == Side.RIGHT) 0f else 1f
    val going = outer(turn.effect, off = gone, moved = -way * gone, hinge = outerEdge)
    val coming = outer(turn.effect, off = 1f - gone, moved = way * (1f - gone), hinge = 1f - outerEdge)
    // The page that stays is shown as part of the view being left; its twin in the other is not seen.
    return if (turn.toward == Side.RIGHT) {
        TurnLook(leaving = listOf(going, staying), arriving = listOf(hidden, coming), arrivingOnTop = false)
    } else {
        TurnLook(leaving = listOf(staying, going), arriving = listOf(coming, hidden), arrivingOnTop = false)
    }
}

/**
 * An outer page that is [off] the screen, from 0, wholly there, to 1, gone: where it would be
 * [moved] to by sliding, and the edge it would fold about as its [hinge].
 */
private fun outer(effect: TurnEffect, off: Float, moved: Float, hinge: Float): Sheet = when (effect) {
    TurnEffect.FLIP -> lifting(off, hinge)
    TurnEffect.SLIDE -> Sheet(moved = moved, strength = 1f - off)
    else -> Sheet(strength = 1f - off)
}
