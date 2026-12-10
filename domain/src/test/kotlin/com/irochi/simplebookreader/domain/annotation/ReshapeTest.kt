package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReshapeTest {
    private val page = PageIndex(0)
    private fun p(x: Float, y: Float) = PagePoint(x, y)
    private val black = InkColor(0xFF000000.toInt())
    private val note = PageAnnotation.Note(page, p(0.4f, 0.4f), "stays")

    private fun line(
        vararg points: PagePoint,
        kind: PenKind = PenKind.PEN,
        color: InkColor = black,
        width: Float = 0.004f,
    ) =
        PageAnnotation.Ink(page, Stroke(points.toList(), color, width, kind))

    private fun pointsOf(annotation: PageAnnotation) = (annotation as PageAnnotation.Ink).stroke.points

    private fun strokeOf(annotation: PageAnnotation) = (annotation as PageAnnotation.Ink).stroke

    @Test
    fun `the box around lines is the smallest that holds them all`() {
        val box = boxAround(listOf(line(p(0.2f, 0.5f), p(0.4f, 0.3f)), note, line(p(0.6f, 0.35f), p(0.1f, 0.7f))))

        assertEquals(PageBox(0.1f, 0.3f, 0.6f, 0.7f), box)
        assertNull(boxAround(listOf(note)), "there is no line to put a box around")
        assertNull(boxAround(emptyList()))
    }

    @Test
    fun `a box holds the points inside it and on its edge`() {
        val box = PageBox(0.2f, 0.3f, 0.6f, 0.7f)

        assertTrue(box.holds(p(0.4f, 0.5f)))
        assertTrue(box.holds(p(0.2f, 0.7f)))
        assertFalse(box.holds(p(0.19f, 0.5f)))
        assertFalse(box.holds(p(0.61f, 0.5f)))
        assertFalse(box.holds(p(0.4f, 0.29f)))
        assertFalse(box.holds(p(0.4f, 0.71f)))
    }

    @Test
    fun `a move takes every point of a line along and leaves a note where it is`() {
        val moved = line(p(0.2f, 0.3f), p(0.4f, 0.5f)).moved(Shift(0.1f, -0.2f))

        assertEquals(0.3f, pointsOf(moved)[0].x, 0.0001f)
        assertEquals(0.1f, pointsOf(moved)[0].y, 0.0001f)
        assertEquals(0.5f, pointsOf(moved)[1].x, 0.0001f)
        assertEquals(0.3f, pointsOf(moved)[1].y, 0.0001f)
        assertEquals(note, note.moved(Shift(0.1f, 0.1f)))
    }

    @Test
    fun `a box is moved only as far as the page goes`() {
        val box = PageBox(0.2f, 0.3f, 0.6f, 0.7f)

        assertEquals(Shift(0.1f, -0.1f), box.shiftWithin(0.1f, -0.1f))
        assertEquals(Shift(1f - 0.6f, 1f - 0.7f), box.shiftWithin(0.9f, 0.9f), "right and down to the page's edge")
        assertEquals(Shift(-0.2f, -0.3f), box.shiftWithin(-0.9f, -0.9f), "left and up to the page's edge")
        val stray = pointsOf(line(p(0.9f, 0.1f)).moved(Shift(0.5f, -0.5f))).single()
        assertEquals(p(1f, 0f), stray, "a stray point stops at the edge")
    }

    @Test
    fun `growing a line keeps the anchor where it is and makes the line as much thicker`() {
        val grown = line(p(0.2f, 0.2f), p(0.4f, 0.3f)).scaled(2f, anchor = p(0.2f, 0.2f))

        assertEquals(p(0.2f, 0.2f), pointsOf(grown)[0])
        assertEquals(0.6f, pointsOf(grown)[1].x, 0.0001f)
        assertEquals(0.4f, pointsOf(grown)[1].y, 0.0001f)
        assertEquals(0.008f, strokeOf(grown).widthOfPage, 0.00001f)
        assertEquals(note, note.scaled(2f, p(0f, 0f)))
    }

    @Test
    fun `a box grows only until it meets the page's edge and never shrinks to nothing`() {
        val box = PageBox(0.2f, 0.2f, 0.4f, 0.4f)

        assertEquals(2f, box.scaleWithin(p(0.2f, 0.2f), 2f))
        assertEquals(4f, box.scaleWithin(p(0.2f, 0.2f), 9f), 0.0001f, "the far side reaches the edge at four times")
        assertEquals(2f, box.scaleWithin(p(0.4f, 0.4f), 9f), 0.0001f, "towards the top left there is room for twice")
        assertEquals(0.1f, box.scaleWithin(p(0.2f, 0.2f), 0.001f))
        assertEquals(0.5f, box.scaleWithin(p(0.2f, 0.2f), 0.5f))
        assertEquals(0.1f, PageBox(0f, 0f, 1f, 1f).scaleWithin(p(0.5f, 0.5f), 0.01f))
        val whole = PageBox(0f, 0f, 1f, 1f)
        assertEquals(1f, whole.scaleWithin(p(0f, 0f), 3f), 0.0001f, "a box as large as the page cannot grow")
    }

    @Test
    fun `a line takes a new colour and stays as see-through as it was`() {
        val marker = line(p(0.2f, 0.2f), kind = PenKind.HIGHLIGHTER, color = InkColor(0x59FFEB3B))

        assertEquals(InkColor(0x59D32F2F), strokeOf(marker.recoloured(InkColor(PenColor.RED.argb))).color)
        val red = InkColor(PenColor.RED.argb)
        assertEquals(red, strokeOf(line(p(0.2f, 0.2f)).recoloured(red)).color)
        assertEquals(note, note.recoloured(black))
    }

    @Test
    fun `a line takes the thickness chosen, as thick as a line of its kind is at it`() {
        assertEquals(0.008f, strokeOf(line(p(0.2f, 0.2f)).lineWidth(PenWidth.THICK)).widthOfPage)
        val marker = line(p(0.2f, 0.2f), kind = PenKind.HIGHLIGHTER)
        assertEquals(0.02f, strokeOf(marker.lineWidth(PenWidth.THIN)).widthOfPage)
        assertEquals(0.055f, strokeOf(line(p(0.2f, 0.2f), kind = PenKind.TAPE).lineWidth(PenWidth.THICK)).widthOfPage)
        assertEquals(note, note.lineWidth(PenWidth.THICK))
    }
}
