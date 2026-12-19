package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.cos

class TurnLookTest {
    private val twoToTwo = PagesTurned(leaving = 2, arriving = 2)
    private val oneToOne = PagesTurned(leaving = 1, arriving = 1)

    private fun flip(toward: Side, progress: Float, pages: PagesTurned = twoToTwo, forward: Side = Side.RIGHT) =
        lookOf(Turning(TurnEffect.FLIP, toward, progress, pages, forward))

    private fun assertSheet(expected: Sheet, actual: Sheet) {
        assertEquals(expected.lifted, actual.lifted, 0.001f, "lifted")
        assertEquals(expected.hinge, actual.hinge, 0.001f, "hinge")
        assertEquals(expected.slid, actual.slid, 0.001f, "slid")
        assertEquals(expected.strength, actual.strength, 0.001f, "strength")
        assertEquals(expected.shade, actual.shade, 0.001f, "shade")
        assertEquals(expected.moved, actual.moved, 0.001f, "moved")
    }

    @Test
    fun `before an open book is turned its pages lie flat and hide those to come`() {
        val look = flip(Side.RIGHT, 0f)

        assertFalse(look.arrivingOnTop)
        assertSheet(Sheet(), look.leaving[0])
        assertSheet(Sheet(lifted = 0f, hinge = 0f), look.leaving[1])
        assertSheet(Sheet(strength = 0f), look.arriving[0])
        assertSheet(Sheet(shade = 0.12f), look.arriving[1])
    }

    @Test
    fun `in the first half the right page of an open book lifts about the spine`() {
        val look = flip(Side.RIGHT, 0.25f)

        assertFalse(look.arrivingOnTop)
        assertSheet(Sheet(), look.leaving[0])
        assertSheet(Sheet(lifted = 60f, hinge = 0f, shade = 0.1f), look.leaving[1])
        assertSheet(Sheet(strength = 0f), look.arriving[0])
        assertSheet(Sheet(shade = 0.06f), look.arriving[1])
    }

    @Test
    fun `in the second half its other side comes down as the new left page`() {
        val look = flip(Side.RIGHT, 0.75f)

        assertTrue(look.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 1f, shade = 0.1f), look.arriving[0])
        assertSheet(Sheet(), look.arriving[1])
        assertSheet(Sheet(shade = 0.06f), look.leaving[0])
        assertSheet(Sheet(strength = 0f), look.leaving[1])
    }

    @Test
    fun `half-way the turning page stands on edge`() {
        val look = flip(Side.RIGHT, 0.5f)

        assertTrue(look.arrivingOnTop)
        assertSheet(Sheet(lifted = 90f, hinge = 1f, shade = 0.2f), look.arriving[0])
        assertSheet(Sheet(shade = 0f), look.leaving[0])
    }

    @Test
    fun `once turned the new pages lie flat and hide the old`() {
        val look = flip(Side.RIGHT, 1f)

        assertTrue(look.arrivingOnTop)
        assertSheet(Sheet(lifted = 0f, hinge = 1f), look.arriving[0])
        assertSheet(Sheet(), look.arriving[1])
        assertSheet(Sheet(strength = 0f), look.leaving[1])
    }

    @Test
    fun `turning an open book the other way is the same seen in a mirror`() {
        val first = flip(Side.LEFT, 0.25f)
        assertFalse(first.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 1f, shade = 0.1f), first.leaving[0])
        assertSheet(Sheet(), first.leaving[1])
        assertSheet(Sheet(shade = 0.06f), first.arriving[0])
        assertSheet(Sheet(strength = 0f), first.arriving[1])

        val second = flip(Side.LEFT, 0.75f)
        assertTrue(second.arrivingOnTop)
        assertSheet(Sheet(), second.arriving[0])
        assertSheet(Sheet(lifted = 60f, hinge = 0f, shade = 0.1f), second.arriving[1])
        assertSheet(Sheet(strength = 0f), second.leaving[0])
        assertSheet(Sheet(shade = 0.06f), second.leaving[1])
    }

    @Test
    fun `going on a single page lifts about the edge it is bound at and shows the next under it`() {
        val look = flip(Side.RIGHT, 0.5f, oneToOne)

        assertFalse(look.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 0f, shade = 0.1f), look.leaving.single())
        assertSheet(Sheet(shade = 0.06f), look.arriving.single())
    }

    @Test
    fun `going back the page before comes down over the one being read`() {
        val look = flip(Side.LEFT, 0.25f, oneToOne)

        assertTrue(look.arrivingOnTop)
        assertSheet(Sheet(lifted = 75.522f, hinge = 0f, shade = 0.15f), look.arriving.single())
        assertSheet(Sheet(shade = 0.03f), look.leaving.single())
    }

    @Test
    fun `a book read from right to left is bound at the right edge`() {
        val on = flip(Side.LEFT, 0.5f, oneToOne, forward = Side.LEFT)
        assertFalse(on.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 1f, shade = 0.1f), on.leaving.single())

        val back = flip(Side.RIGHT, 0.5f, oneToOne, forward = Side.LEFT)
        assertTrue(back.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 1f, shade = 0.1f), back.arriving.single())
    }

    private val coverToTwo = PagesTurned(leaving = 1, arriving = 2)
    private val twoToLast = PagesTurned(leaving = 2, arriving = 1)

    @Test
    fun `a cover standing alone lifts about its inner edge, over the right page of the two to come`() {
        val opening = flip(Side.RIGHT, 0.25f, coverToTwo)

        assertFalse(opening.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 0f, shade = 0.1f, moved = 0.125f), opening.leaving.single())
        assertSheet(Sheet(strength = 0f, moved = -0.375f), opening.arriving[0])
        assertSheet(Sheet(shade = 0.06f, moved = -0.375f), opening.arriving[1])
    }

    @Test
    fun `the other side of the cover comes down as the left page, with nothing under it`() {
        val opening = flip(Side.RIGHT, 0.75f, coverToTwo)

        assertTrue(opening.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 1f, shade = 0.1f, moved = -0.125f), opening.arriving[0])
        assertSheet(Sheet(moved = -0.125f), opening.arriving[1])
        assertSheet(Sheet(strength = 0f, moved = 0.375f), opening.leaving.single())
    }

    @Test
    fun `a book opening from its cover moves over until its spine is in the middle`() {
        val closed = flip(Side.RIGHT, 0f, coverToTwo)
        val open = flip(Side.RIGHT, 1f, coverToTwo)

        assertSheet(Sheet(), closed.leaving.single())
        closed.arriving.forEach { assertEquals(-0.5f, it.moved, 0.001f) }
        open.arriving.forEach {
            assertEquals(0f, it.lifted, 0.001f)
            assertEquals(0f, it.moved, 0.001f)
        }
        assertEquals(0.5f, open.leaving.single().moved, 0.001f)
    }

    @Test
    fun `the last page standing alone comes down across the spine as the right page before it lifts`() {
        val lifting = flip(Side.RIGHT, 0.25f, twoToLast)
        assertSheet(Sheet(moved = 0.125f), lifting.leaving[0])
        assertSheet(Sheet(lifted = 60f, hinge = 0f, shade = 0.1f, moved = 0.125f), lifting.leaving[1])
        assertSheet(Sheet(strength = 0f, moved = -0.375f), lifting.arriving.single())

        val comingDown = flip(Side.RIGHT, 0.75f, twoToLast)
        assertTrue(comingDown.arrivingOnTop)
        assertSheet(Sheet(lifted = 60f, hinge = 1f, shade = 0.1f, moved = -0.125f), comingDown.arriving.single())
        assertSheet(Sheet(shade = 0.06f, moved = 0.375f), comingDown.leaving[0])
        assertSheet(Sheet(strength = 0f, moved = 0.375f), comingDown.leaving[1])
    }

    @Test
    fun `going back to the cover the left page goes over the spine and the cover comes down on the right`() {
        val closing = flip(Side.LEFT, 0.25f, twoToLast)
        assertSheet(Sheet(lifted = 60f, hinge = 1f, shade = 0.1f, moved = -0.125f), closing.leaving[0])
        assertSheet(Sheet(moved = -0.125f), closing.leaving[1])
        assertSheet(Sheet(strength = 0f, moved = 0.375f), closing.arriving.single())

        val closed = flip(Side.LEFT, 0.75f, twoToLast)
        assertSheet(Sheet(lifted = 60f, hinge = 0f, shade = 0.1f, moved = 0.125f), closed.arriving.single())
    }

    private fun byOne(effect: TurnEffect, toward: Side, progress: Float) =
        lookOf(Turning(effect, toward, progress, twoToTwo, Side.RIGHT, kept = 1))

    @Test
    fun `going on by one page the page that stays moves over and its twin is not seen`() {
        TurnEffect.entries.filter { it != TurnEffect.NONE }.forEach { effect ->
            val look = byOne(effect, Side.RIGHT, 0.25f)

            assertFalse(look.arrivingOnTop)
            assertSheet(Sheet(moved = -0.25f), look.leaving[1])
            assertSheet(Sheet(strength = 0f), look.arriving[0])
        }
    }

    @Test
    fun `turning like a book the outer pages fold about their outer edges and stay edge to edge`() {
        val look = byOne(TurnEffect.FLIP, Side.RIGHT, 0.25f)

        assertSheet(Sheet(lifted = 41.41f, hinge = 0f, shade = 0.05f), look.leaving[0])
        assertSheet(Sheet(lifted = 75.522f, hinge = 1f, shade = 0.15f), look.arriving[1])
        // Seen from in front a page lifted this far is as wide as what is left of it.
        assertEquals(0.75f, cos(Math.toRadians(look.leaving[0].lifted.toDouble())).toFloat(), 0.001f)
        assertEquals(0.25f, cos(Math.toRadians(look.arriving[1].lifted.toDouble())).toFloat(), 0.001f)
    }

    @Test
    fun `sliding by one page all three move over, the outer ones fading`() {
        val look = byOne(TurnEffect.SLIDE, Side.RIGHT, 0.25f)

        assertSheet(Sheet(moved = -0.25f, strength = 0.75f), look.leaving[0])
        assertSheet(Sheet(moved = 0.75f, strength = 0.25f), look.arriving[1])
    }

    @Test
    fun `fading by one page the outer ones fade where they lie`() {
        val look = byOne(TurnEffect.FADE, Side.RIGHT, 0.25f)

        assertSheet(Sheet(strength = 0.75f), look.leaving[0])
        assertSheet(Sheet(strength = 0.25f), look.arriving[1])
    }

    @Test
    fun `going back by one page is the same seen in a mirror`() {
        val look = byOne(TurnEffect.FLIP, Side.LEFT, 0.25f)

        assertSheet(Sheet(moved = 0.25f), look.leaving[0])
        assertSheet(Sheet(lifted = 41.41f, hinge = 1f, shade = 0.05f), look.leaving[1])
        assertSheet(Sheet(lifted = 75.522f, hinge = 0f, shade = 0.15f), look.arriving[0])
        assertSheet(Sheet(strength = 0f), look.arriving[1])
    }

    @Test
    fun `without an effect pages that go on by one are simply there`() {
        val look = byOne(TurnEffect.NONE, Side.RIGHT, 0.25f)

        look.leaving.forEach { assertEquals(0f, it.strength) }
        look.arriving.forEach { assertSheet(Sheet(), it) }
    }

    @Test
    fun `two pages giving way to two more stay where they are`() {
        val turning = flip(Side.RIGHT, 0.25f)

        (turning.leaving + turning.arriving).forEach { assertEquals(0f, it.moved, 0.001f) }
    }

    @Test
    fun `the free edge of a lifting page is seen to cross it evenly, keeping up with the finger`() {
        listOf(0.1f, 0.3f, 0.6f, 0.9f).forEach { progress ->
            val lifted = flip(Side.RIGHT, progress, oneToOne).leaving.single().lifted
            assertEquals(1f - progress, cos(Math.toRadians(lifted.toDouble())).toFloat(), 0.001f)
        }
    }

    @Test
    fun `sliding pages cross the screen together`() {
        val toRight = lookOf(Turning(TurnEffect.SLIDE, Side.RIGHT, 0.25f, twoToTwo, Side.RIGHT))
        assertTrue(toRight.arrivingOnTop)
        toRight.leaving.forEach { assertSheet(Sheet(slid = -0.25f), it) }
        toRight.arriving.forEach { assertSheet(Sheet(slid = 0.75f), it) }

        val toLeft = lookOf(Turning(TurnEffect.SLIDE, Side.LEFT, 0.25f, oneToOne, Side.RIGHT))
        assertSheet(Sheet(slid = 0.25f), toLeft.leaving.single())
        assertSheet(Sheet(slid = -0.75f), toLeft.arriving.single())
    }

    @Test
    fun `fading pages grow stronger over the ones they replace, which fade away under them`() {
        val look = lookOf(Turning(TurnEffect.FADE, Side.RIGHT, 0.5f, oneToOne, Side.RIGHT))

        assertTrue(look.arrivingOnTop)
        // The page left holds on longer than the other takes to come: little of what lies behind shows through.
        assertSheet(Sheet(strength = 0.75f), look.leaving.single())
        assertSheet(Sheet(strength = 0.5f), look.arriving.single())
    }

    @Test
    fun `a page left by fading is all there at first and quite gone at the end, whatever its size`() {
        fun left(progress: Float) =
            lookOf(Turning(TurnEffect.FADE, Side.RIGHT, progress, oneToOne, Side.RIGHT)).leaving.single()

        assertSheet(Sheet(), left(0f))
        assertSheet(Sheet(strength = 0f), left(1f))
    }

    @Test
    fun `fading between one page and two the pages left fade away as well`() {
        val toOne = lookOf(Turning(TurnEffect.FADE, Side.RIGHT, 0.5f, PagesTurned(2, 1), Side.RIGHT))
        val toTwo = lookOf(Turning(TurnEffect.FADE, Side.LEFT, 0.8f, PagesTurned(1, 2), Side.RIGHT))

        assertEquals(2, toOne.leaving.size)
        toOne.leaving.forEach { assertSheet(Sheet(strength = 0.75f), it) }
        assertSheet(Sheet(strength = 0.5f), toOne.arriving.single())
        assertSheet(Sheet(strength = 0.36f), toTwo.leaving.single())
        assertEquals(2, toTwo.arriving.size)
        toTwo.arriving.forEach { assertSheet(Sheet(strength = 0.8f), it) }
        assertTrue(toTwo.arrivingOnTop)
    }

    @Test
    fun `without an effect the new pages are simply there`() {
        val look = lookOf(Turning(TurnEffect.NONE, Side.RIGHT, 0.4f, PagesTurned(2, 1), Side.RIGHT))

        assertTrue(look.arrivingOnTop)
        look.leaving.forEach { assertSheet(Sheet(strength = 0f), it) }
        assertSheet(Sheet(), look.arriving.single())
    }

    @Test
    fun `a turn never goes past its ends`() {
        assertSheet(Sheet(lifted = 0f, hinge = 0f), flip(Side.RIGHT, -0.5f, oneToOne).leaving.single())
        assertSheet(Sheet(lifted = 90f, hinge = 0f, shade = 0.2f), flip(Side.RIGHT, 1.5f, oneToOne).leaving.single())
        val slid = lookOf(Turning(TurnEffect.SLIDE, Side.RIGHT, 3f, oneToOne, Side.RIGHT))
        assertSheet(Sheet(slid = 0f), slid.arriving.single())
    }

    private val ten = PageCount(10)
    private val facing = ReadingLayout(ViewMode.Spread(coverAlone = true), PageTurnDirection.LEFT_TO_RIGHT)

    @Test
    fun `the view a turn away lies where the book goes on, or back the other way`() {
        assertEquals(PageIndex(3), anchorToward(Side.RIGHT, PageIndex(1), ten, facing))
        assertEquals(PageIndex(0), anchorToward(Side.LEFT, PageIndex(1), ten, facing))
        assertEquals(PageIndex(3), anchorToward(Side.RIGHT, PageIndex(2), ten, facing), "from either page of a view")

        val rightToLeft = facing.copy(direction = PageTurnDirection.RIGHT_TO_LEFT)
        assertEquals(PageIndex(3), anchorToward(Side.LEFT, PageIndex(1), ten, rightToLeft))
        assertEquals(PageIndex(0), anchorToward(Side.RIGHT, PageIndex(1), ten, rightToLeft))
    }

    @Test
    fun `nothing lies beyond either end of the book`() {
        assertNull(anchorToward(Side.LEFT, PageIndex(0), ten, facing))
        assertNull(anchorToward(Side.RIGHT, PageIndex(9), ten, facing))
        assertNull(anchorToward(Side.RIGHT, PageIndex(0), PageCount(1), ReadingLayout.DEFAULT))
    }

    @Test
    fun `a change of page is a turn only when the views are neighbours`() {
        val single = ReadingLayout.DEFAULT

        assertEquals(Side.RIGHT, sideOfTurn(PageIndex(4), PageIndex(5), ten, single))
        assertEquals(Side.LEFT, sideOfTurn(PageIndex(4), PageIndex(3), ten, single))
        assertNull(sideOfTurn(PageIndex(4), PageIndex(6), ten, single))
        assertNull(sideOfTurn(PageIndex(4), PageIndex(4), ten, single))
        assertEquals(Side.RIGHT, sideOfTurn(PageIndex(1), PageIndex(3), ten, facing))
        assertNull(sideOfTurn(PageIndex(1), PageIndex(5), ten, facing))
    }

    @Test
    fun `a tap in an outer third of the pages asks for a turn toward that side`() {
        assertEquals(Side.LEFT, PageAsk.sideTappedAt(299f, 900))
        assertNull(PageAsk.sideTappedAt(300f, 900))
        assertNull(PageAsk.sideTappedAt(600f, 900))
        assertEquals(Side.RIGHT, PageAsk.sideTappedAt(601f, 900))
    }

    @Test
    fun `a drag pulls pages in from the side it moves away from, once it is long enough`() {
        assertEquals(Side.RIGHT, PageAsk.sidePulled(-80f))
        assertEquals(Side.LEFT, PageAsk.sidePulled(80f))
        assertNull(PageAsk.sidePulled(-79f))
        assertNull(PageAsk.sidePulled(79f))
        assertEquals(Side.LEFT, Side.RIGHT.other)
        assertEquals(Side.RIGHT, Side.LEFT.other)
        assertEquals(OpenPages(across = 1, forward = Side.RIGHT), OpenPages(), "one page of a book read left to right")
    }
}
