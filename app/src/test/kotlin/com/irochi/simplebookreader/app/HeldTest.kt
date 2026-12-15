package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.annotate.Ground
import com.irochi.simplebookreader.app.annotate.HeldOnGround
import com.irochi.simplebookreader.app.annotate.HeldOnPage
import com.irochi.simplebookreader.app.annotate.Lot
import com.irochi.simplebookreader.app.annotate.PageOnScreen
import com.irochi.simplebookreader.app.annotate.Selection
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.asOneStroke
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * What is picked as a finger takes hold of it: on the ground, where the pages on the screen hold
 * all of it, and else on the page it was picked on, every line staying on its own page.
 */
class HeldTest {
    private val left = PageIndex(0)
    private val right = PageIndex(1)
    private val picture = IntSize(100, 100)
    private val seat = PageOnScreen(left)
    private val spread = Ground(
        seat,
        listOf(
            Lot(seat, picture, Offset.Zero, Offset(1f, 1f)),
            Lot(PageOnScreen(right), picture, Offset(100f, 0f), Offset(1f, 1f)),
        ),
    )

    private fun line(on: PageIndex, from: PagePoint, to: PagePoint) =
        PageAnnotation.Ink(on, Stroke(listOf(from, to), InkColor(-16777216), 0.02f, PenKind.PEN))

    private fun points(line: PageAnnotation) =
        (line as PageAnnotation.Ink).stroke.points.map { hundredths(it.x) to hundredths(it.y) }

    private fun hundredths(value: Float) = Math.round(value * 100) / 100f

    /** Compared to the hundredth of a pixel: what is measured on the ground is measured in fractions. */
    private fun assertNear(expected: Rect, actual: Rect?, message: String = "") {
        val sides = listOf(actual?.left, actual?.top, actual?.right, actual?.bottom)
            .map { it?.let { side -> Math.round(side * 100) / 100f } }
        assertEquals(listOf(expected.left, expected.top, expected.right, expected.bottom), sides, message)
    }

    @Test
    fun `held on the ground, what is picked goes over the edge and no further than the pages reach`() {
        val picked = Selection(left, listOf(line(left, PagePoint(0.2f, 0.2f), PagePoint(0.6f, 0.4f))))
        val held = HeldOnGround.of(spread, picked) { "new" }!!
        assertNear(Rect(20f, 20f, 60f, 40f), held.box)
        assertTrue(held.resizes)

        val carried = held.moved(Offset(100f, 10f))
        assertEquals(listOf(right), carried.lines.map { it.page })
        assertEquals(listOf(0.2f to 0.3f, 0.6f to 0.5f), points(carried.lines.single()))
        assertNear(Rect(120f, 30f, 160f, 50f), carried.box)
        assertTrue(carried.from === seat && carried.resizes)

        val furthest = held.moved(Offset(900f, 900f))
        assertNear(Rect(160f, 80f, 200f, 100f), furthest.box, "it stops at the far corner of the page beside")
        assertNull(furthest.boxSeenFrom(PageOnScreen(right)), "a page not laid out has nowhere to show the box")
    }

    @Test
    fun `held on the ground, what is picked grows over the edge, each page keeping its share of one stroke`() {
        val picked = Selection(left, listOf(line(left, PagePoint(0.5f, 0.2f), PagePoint(0.9f, 0.4f))))
        val held = HeldOnGround.of(spread, picked) { "new" }!!

        val grown = held.sized(2f, Offset(50f, 20f))

        assertNear(Rect(50f, 20f, 130f, 60f), grown.box)
        assertEquals(listOf(left, right), grown.lines.map { it.page })
        assertEquals(listOf("new", "new"), grown.lines.map { (it as PageAnnotation.Ink).stroke.whole })
        assertEquals(listOf(0.5f to 0.2f, 1f to 0.45f), points(grown.lines[0]))
        assertEquals(listOf(0f to 0.45f, 0.3f to 0.6f), points(grown.lines[1]))
        assertEquals(0.04f, (grown.lines[0] as PageAnnotation.Ink).stroke.widthOfPage, 0.0001f, "twice as thick")
        val largest = held.sized(9f, Offset(50f, 20f)).box
        assertEquals(3.75f, largest.height / 20f, 0.01f, "no further than the room's far side")
    }

    @Test
    fun `a stroke that runs on over a page not on the screen is held on its page, and stays against the edge`() {
        val stroke = listOf(
            line(left, PagePoint(0.5f, 0.3f), PagePoint(1f, 0.3f)),
            line(PageIndex(7), PagePoint(0f, 0.3f), PagePoint(0.5f, 0.3f)),
        ).asOneStroke("s1")
        val picked = Selection(left, stroke.take(1), beside = stroke.drop(1))
        assertNull(HeldOnGround.of(spread, picked))
        assertNull(HeldOnPage.of(PageOnScreen(right), picked, picture), "only the page it was picked on holds it")

        val held = HeldOnPage.of(seat, picked, picture)!!
        assertNear(Rect(50f, 30f, 100f, 30f), held.box)
        assertFalse(held.resizes)

        val carried = held.moved(Offset(-30f, 20f))
        assertEquals(listOf(0.5f to 0.5f, 1f to 0.5f), points(carried.lines[0]), "down, and not away from the edge")
        assertEquals(listOf(0f to 0.5f, 0.5f to 0.5f), points(carried.lines[1]), "the stretch out of sight as far")
        assertNear(Rect(50f, 50f, 100f, 50f), carried.box)
        assertFalse(carried.resizes)
    }

    @Test
    fun `what is held on its page alone is resized there, within the page`() {
        val picked = Selection(left, listOf(line(left, PagePoint(0.2f, 0.2f), PagePoint(0.4f, 0.4f))))
        assertNull(HeldOnPage.of(seat, Selection(left, emptyList()), picture), "nothing picked, nothing to hold")
        val held = HeldOnPage.of(seat, picked, picture)!!
        assertTrue(held.resizes)

        val grown = held.sized(2f, Offset(20f, 20f))
        assertEquals(listOf(0.2f to 0.2f, 0.6f to 0.6f), points(grown.lines.single()))
        assertEquals(0.04f, (grown.lines.single() as PageAnnotation.Ink).stroke.widthOfPage, 0.0001f)
        assertNear(Rect(20f, 20f, 60f, 60f), grown.box)
        assertNear(Rect(20f, 20f, 100f, 100f), held.sized(9f, Offset(20f, 20f)).box, "no larger than the page")
    }
}
