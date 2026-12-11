package com.irochi.simplebookreader.domain.reading

import kotlin.math.acos

/**
 * A turn of the page part-way through: the view being left gives way to the one arriving from
 * [toward]. [progress] runs from 0, nothing turned yet, to 1, the turn done.
 */
data class Turning(
    val effect: TurnEffect,
    /** The side of the screen the arriving pages come from. */
    val toward: Side,
    val progress: Float,
    /** How many pages the view being left shows, and how many the one arriving. */
    val pages: PagesTurned,
    /** The side the book goes on toward: a turn toward it goes on in the book, one away from it goes back. */
    val forward: Side,
)

/** How many pages are on screen before a turn and after it. */
data class PagesTurned(val leaving: Int, val arriving: Int)

/**
 * How one page looks part-way through a turn. A page at rest is a sheet with nothing changed.
 */
data class Sheet(
    /**
     * Degrees the page has lifted off the book, turning about its [hinge]: 0 lies flat, at 90 it
     * stands on edge and cannot be seen.
     */
    val lifted: Float = 0f,
    /**
     * Where the line it turns about is, in widths of the page from its left edge: 0 is its left
     * edge and 1 its right. Two pages turning as one sheet share a hinge, which then lies outside one of them.
     */
    val hinge: Float = 0f,
    /** How far it has slid sideways, in widths of the screen; to the left is negative. */
    val slid: Float = 0f,
    /** From 0, not there at all, to 1, fully there. */
    val strength: Float = 1f,
    /** How much darker it is, from 0 to 1: a page turning away from the light, or one in another's shadow. */
    val shade: Float = 0f,
    /** How far it lies from its own place, in widths of the page; to the left is negative. */
    val moved: Float = 0f,
)

/** How everything on screen looks part-way through a turn: each page of both views, from left to right. */
data class TurnLook(val leaving: List<Sheet>, val arriving: List<Sheet>, val arrivingOnTop: Boolean)

/** The look of [turn] at this moment. Without an effect the arriving pages are simply there. */
fun lookOf(turn: Turning): TurnLook {
    val at = turn.copy(progress = turn.progress.coerceIn(0f, 1f))
    return when (at.effect) {
        TurnEffect.FLIP -> if (at.pages.ofAnOpenBook) openBook(at) else oneSheet(at)
        TurnEffect.SLIDE -> slide(at)
        TurnEffect.FADE -> fade(at)
        TurnEffect.NONE -> TurnLook(flat(at.pages.leaving, strength = 0f), flat(at.pages.arriving), true)
    }
}

/**
 * Whether the turn is one of a book lying open at two pages. A page standing alone at either end
 * of such a book, its cover or its last page, still turns over the spine like the others.
 */
private val PagesTurned.ofAnOpenBook: Boolean get() = leaving + arriving > 2

private fun flat(count: Int, strength: Float = 1f, shade: Float = 0f) =
    List(count) { Sheet(strength = strength, shade = shade) }

/**
 * Two facing pages give way to two more as in an open book: the page on the side being turned to
 * lifts and goes over the spine, and its other side comes down as the page across from it.
 *
 * A page standing alone, the cover or the last page, turns the same way with the place across
 * from it empty. At rest it lies in the middle of the screen, so the book moves over by half a
 * page while it turns: the spine starts at the edge of the lone page and ends in the middle, or
 * the other way round.
 */
private fun openBook(turn: Turning): TurnLook {
    val firstHalf = turn.progress < HALF
    val off = if (firstHalf) turn.progress / HALF else (1f - turn.progress) / HALF
    val hingedLeft = (turn.toward == Side.RIGHT) == firstHalf
    val turningPage = lifting(off, hinge = if (hingedLeft) 0f else 1f)
    val covered = Sheet(strength = 0f)
    // The view the turning page belongs to: first its own side lifts, then the far side comes down.
    val turningView = pair(turn.toward, firstHalf, turningPage, Sheet())
    val otherView = pair(turn.toward, firstHalf, under(off), covered)
    val leaving = if (firstHalf) turningView else otherView
    val arriving = if (firstHalf) otherView else turningView
    val way = if (turn.pages == BOTH_OPEN) 0f else if (turn.toward == Side.RIGHT) HALF else -HALF
    return TurnLook(
        // A lone page being left is the one on the side turned to; a lone one arriving lies across from it.
        leaving.there(turn.pages.leaving, turn.toward).map { it.copy(moved = way * turn.progress) },
        arriving.there(turn.pages.arriving, turn.toward.other).map { it.copy(moved = -way * (1f - turn.progress)) },
        arrivingOnTop = !firstHalf,
    )
}

private val BOTH_OPEN = PagesTurned(leaving = 2, arriving = 2)

/** Of two facing pages, those that are there: both, or with [count] 1 only the one on [side]. */
private fun List<Sheet>.there(count: Int, side: Side): List<Sheet> =
    if (count == size) this else listOf(if (side == Side.LEFT) first() else last())

/**
 * Two pages from left to right: [near] on the side being turned to in the first half, and across
 * from it in the second.
 */
private fun pair(toward: Side, firstHalf: Boolean, near: Sheet, far: Sheet): List<Sheet> =
    if ((toward == Side.RIGHT) == firstHalf) listOf(far, near) else listOf(near, far)

/**
 * Everything on screen turns as one sheet about the edge the book is bound at: going on it lifts
 * away from what comes next, going back it comes down over what was read.
 */
private fun oneSheet(turn: Turning): TurnLook {
    val goingOn = turn.toward == turn.forward
    val off = if (goingOn) turn.progress else 1f - turn.progress
    val count = if (goingOn) turn.pages.leaving else turn.pages.arriving
    val sheet = List(count) { index ->
        lifting(off, hinge = if (turn.forward == Side.RIGHT) 0f - index else (count - index).toFloat())
    }
    val below = List(if (goingOn) turn.pages.arriving else turn.pages.leaving) { under(off) }
    return if (goingOn) TurnLook(sheet, below, false) else TurnLook(below, sheet, true)
}

/**
 * A page that has come [off] the book, from 0, lying flat, to 1, standing on edge. Its free edge
 * is seen to cross the page evenly as it comes off, so that it keeps up with a finger pulling it;
 * turning away from the light it darkens.
 */
private fun lifting(off: Float, hinge: Float) =
    Sheet(lifted = Math.toDegrees(acos(1.0 - off)).toFloat(), hinge = hinge, shade = off * DARKEST_TURNING)

/** A page under one that has come [off] the book: in its shadow, deepest while the other lies nearly flat on it. */
private fun under(off: Float) = Sheet(shade = (1f - off) * DEEPEST_SHADOW)

/** The pages move across together, the arriving ones right behind those leaving. */
private fun slide(turn: Turning): TurnLook {
    val way = if (turn.toward == Side.RIGHT) 1f else -1f
    val leaving = List(turn.pages.leaving) { Sheet(slid = -way * turn.progress) }
    val arriving = List(turn.pages.arriving) { Sheet(slid = way * (1f - turn.progress)) }
    return TurnLook(leaving, arriving, arrivingOnTop = true)
}

private fun fade(turn: Turning) = TurnLook(
    flat(turn.pages.leaving),
    flat(turn.pages.arriving, strength = turn.progress),
    arrivingOnTop = true,
)

private const val HALF = 0.5f
private const val DARKEST_TURNING = 0.2f
private const val DEEPEST_SHADOW = 0.12f
