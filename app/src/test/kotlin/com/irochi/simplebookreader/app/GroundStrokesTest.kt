package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.annotate.Ground
import com.irochi.simplebookreader.app.annotate.Lot
import com.irochi.simplebookreader.app.annotate.PageOnScreen
import com.irochi.simplebookreader.app.annotate.PagePlacement
import com.irochi.simplebookreader.app.annotate.cut
import com.irochi.simplebookreader.app.annotate.strokesOf
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.asOneStroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * What is picked is put together on the ground the pages lie on, stroke by stroke, changed there,
 * and cut again by the pages it has come to lie on.
 */
class GroundStrokesTest {
    private val left = PageIndex(0)
    private val right = PageIndex(1)

    /** A page's picture, 100 pixels a side unless told otherwise, with its corner at [x] and [y] on the ground. */
    private fun lot(page: PageIndex, x: Float, y: Float = 0f, side: Int = 100) =
        Lot(PageOnScreen(page), IntSize(side, side), Offset(x, y), Offset(1f, 1f))

    private fun ground(vararg lots: Lot) = Ground(lots.first().seat, lots.toList())

    /** Two pages side by side, touching. */
    private val spread = ground(lot(left, 0f), lot(right, 100f))

    private fun line(on: PageIndex, vararg across: Float, y: Float = 0.3f, pressures: List<Float> = emptyList()) =
        PageAnnotation.Ink(
            on,
            Stroke(across.map { PagePoint(it, y) }, InkColor(-16777216), 0.02f, PenKind.PEN, pressures),
        )

    /** What the pages keep of [lines] once every spot of them has gone [by] so far on [ground]. */
    private fun carried(ground: Ground, lines: List<PageAnnotation>, by: Offset, grown: Float = 1f) =
        ground.strokesOf(lines)!!.flatMap { stroke -> ground.cut(stroke.changed(grown) { it + by }) { "new" } }

    private fun across(line: PageAnnotation.Ink) = line.stroke.points.map { Math.round(it.x * 100) / 100f }

    /** Compared to the hundredth of a pixel: what is measured on the ground is measured in fractions. */
    private fun assertNear(expected: Rect, actual: Rect?, message: String = "") {
        val sides = listOf(actual?.left, actual?.top, actual?.right, actual?.bottom)
            .map { it?.let { side -> Math.round(side * 100) / 100f } }
        assertEquals(listOf(expected.left, expected.top, expected.right, expected.bottom), sides, message)
    }

    @Test
    fun `a line carried over the edge lies on the page beside, and leaves nothing behind on the edge`() {
        val kept = carried(spread, listOf(line(left, 0.2f, 0.6f)), Offset(80f, 0f))

        assertEquals(listOf(right), kept.map { it.page }, "its first spot came to lie on the very edge")
        assertEquals(listOf(0f, 0.4f), across(kept.single()))
        assertNull(kept.single().stroke.whole, "a stroke that is one line needs no name")
        assertEquals(0.02f, kept.single().stroke.widthOfPage, "as thick as it was, to the last digit")
    }

    @Test
    fun `a line let go across the edge is one stroke on both pages`() {
        val kept = carried(spread, listOf(line(left, 0.2f, 0.6f)), Offset(60f, 0f))

        assertEquals(listOf(left, right), kept.map { it.page })
        assertEquals(listOf(listOf(0.8f, 1f), listOf(0f, 0.2f)), kept.map(::across))
        assertEquals(listOf("new", "new"), kept.map { it.stroke.whole }, "the two stretches bear one name")
    }

    @Test
    fun `the stretches of a stroke are one line again on the ground, the spot they share said once`() {
        val onTheLeft = line(left, 0.8f, 1f, pressures = listOf(0.2f, 0.4f))
        val stroke = listOf(onTheLeft, line(right, 0f, 0.2f, pressures = listOf(0.4f, 0.8f))).asOneStroke("s1")

        val onGround = spread.strokesOf(stroke)!!.single()
        assertEquals(listOf(listOf(80f, 100f, 120f)), onGround.runs.map { run -> run.spots.map { it.x } })
        assertEquals(listOf(0.2f, 0.4f, 0.8f), onGround.runs.single().pressures)

        val back = carried(spread, stroke, Offset(-60f, 0f))
        assertEquals(listOf(left), back.map { it.page })
        assertEquals(listOf(0.2f, 0.4f, 0.6f), across(back.single()))
        assertNull(back.single().stroke.whole, "all on one page again, it is no longer a stroke in stretches")

        val stayed = carried(spread, stroke, Offset(0f, 20f))
        assertEquals(listOf(left, right), stayed.map { it.page }, "moved along the edge it is cut where it was")
        assertEquals(listOf("s1", "s1"), stayed.map { it.stroke.whole }, "and keeps its own name")
        assertEquals(listOf(2, 2), stayed.map { it.stroke.points.size }, "with no spot said twice at the edge")
        assertEquals(listOf(listOf(0.2f, 0.4f), listOf(0.4f, 0.8f)), stayed.map { it.stroke.pressures })
    }

    @Test
    fun `a stroke that crossed a gap between pages is joined across the gap`() {
        val column = ground(lot(left, 0f), lot(right, 0f, y = 108f))
        fun down(on: PageIndex, from: Float, to: Float) = PageAnnotation.Ink(
            on,
            Stroke(listOf(PagePoint(0.5f, from), PagePoint(0.5f, to)), InkColor(-16777216), 0.02f, PenKind.PEN),
        )
        val stroke = listOf(down(left, 0.9f, 1f), down(right, 0f, 0.1f)).asOneStroke("s1")

        val onGround = column.strokesOf(stroke)!!.single()
        assertEquals(listOf(listOf(90f, 100f, 108f, 118f)), onGround.runs.map { run -> run.spots.map { it.y } })

        val lower = carried(column, stroke, Offset(0f, 50f))
        assertEquals(listOf(right), lower.map { it.page }, "carried down, all of it is on the lower page")
        assertEquals(4, lower.single().stroke.points.size, "with what it lost in the gap drawn straight across")
    }

    @Test
    fun `stretches that do not meet stay apart, and lines without a name are strokes of their own`() {
        val rubbedThrough = listOf(line(left, 0.1f, 0.2f), line(left, 0.7f, 0.8f)).asOneStroke("s1")
        assertEquals(2, spread.strokesOf(rubbedThrough)!!.single().runs.size, "an eraser went through it")
        val kept = carried(spread, rubbedThrough, Offset(0f, 0f))
        assertEquals(listOf("s1", "s1"), kept.map { it.stroke.whole })

        val twins = listOf(line(left, 0.1f, 0.2f), line(left, 0.1f, 0.2f))
        assertEquals(2, spread.strokesOf(twins)!!.size, "two lines alike are still two strokes")
        assertEquals(listOf(null, null), carried(spread, twins, Offset(10f, 0f)).map { it.stroke.whole })
    }

    @Test
    fun `a stroke with a stretch on a page that is not on the screen cannot be put on the ground`() {
        val stroke = listOf(line(left, 0.8f, 1f), line(PageIndex(7), 0f, 0.2f)).asOneStroke("s1")

        assertNull(spread.strokesOf(stroke))
        assertNull(spread.boxAround(stroke))
        assertNull(spread.boxAround(emptyList()))
        assertNull(spread.lotOf(PageIndex(7)))
    }

    @Test
    fun `on a page of another width a line is as thick on the screen as it was, and a mere spot stays a spot`() {
        val wider = ground(lot(left, 0f), lot(right, 100f, side = 200))
        val spot = line(left, 0.5f)

        val kept = carried(wider, listOf(line(left, 0.2f, 0.6f), spot), Offset(100f, 0f))

        assertEquals(listOf(right, right), kept.map { it.page })
        assertEquals(listOf(0.01f, 0.01f), kept.map { it.stroke.widthOfPage }, "the page is twice as wide")
        assertEquals(listOf(listOf(0.1f, 0.3f), listOf(0.25f)), kept.map(::across))

        val grown = carried(spread, listOf(line(left, 0.2f, 0.6f)), Offset(0f, 0f), grown = 2f)
        assertEquals(0.04f, grown.single().stroke.widthOfPage)
    }

    @Test
    fun `the box around what lies on two pages is one, and it stays within the room the pages take up`() {
        val lines = listOf(line(left, 0.5f, 1f), line(right, 0f, 0.5f, y = 0.5f))
        val box = spread.boxAround(lines)

        assertNear(Rect(50f, 30f, 150f, 50f), box)
        assertNear(Rect(0f, 0f, 200f, 100f), spread.room)
        val furthest = spread.shiftWithin(box!!, Offset(500f, -500f))
        assertNear(Rect(100f, 0f, 200f, 20f), box.translate(furthest), "to the far edge of the page beside")
        assertNear(Rect(70f, 40f, 170f, 60f), box.translate(spread.shiftWithin(box, Offset(20f, 10f))))
        assertEquals(1.5f, spread.scaleWithin(box, Offset(50f, 30f), 9f), 0.001f, "until it meets the room's edge")
        assertEquals(1.2f, spread.scaleWithin(box, Offset(50f, 30f), 1.2f), 0.001f)
        assertEquals(Rect.Zero, Ground(PageOnScreen(left), emptyList()).room)
    }

    @Test
    fun `a line on a part of its page that the picture does not show is not held on the ground`() {
        val seat = PageOnScreen(left).also { it.place = PagePlacement(ContentBounds(0.2f, 0f, 0.8f, 1f)) }
        val cropped = Ground(seat, listOf(Lot(seat, IntSize(60, 100), Offset.Zero, Offset(1f, 1f))))

        assertNull(cropped.boxAround(listOf(line(left, 0.1f, 0.5f))), "it begins in the margin that is cut away")
        assertNear(Rect(10f, 30f, 30f, 30f), cropped.boxAround(listOf(line(left, 0.3f, 0.5f))))
        assertEquals(100f, cropped.lotOf(left)!!.pageWidth, 0.001f)
    }
}
