package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The kinds of line the ballpoint and the pencil draw: one thickness, swelling, dashes and dots. */
class PenLinesTest {
    private val across = listOf(PagePoint(0.1f, 0.5f), PagePoint(0.9f, 0.5f))
    private val pressed = listOf(0.2f, 0.9f)
    private val ink = InkColor(0xFF1447FF.toInt())

    private fun ballpoint(line: PenLine) = Pens(penType = PenKind.BALLPOINT).with(PenKind.BALLPOINT, line)

    @Test
    fun `only the ballpoint and the pencil have a kind of line to choose`() {
        assertEquals(listOf(PenKind.BALLPOINT, PenKind.PENCIL), PenKind.entries.filter { it.lined })
        assertNull(Pens().lineOf(PenKind.PEN))
        assertNull(Pens().lineOf(PenKind.HIGHLIGHTER))
    }

    @Test
    fun `until the reader chooses, the ballpoint keeps one thickness and the pencil swells`() {
        assertEquals(PenLine.FIXED, Pens().lineOf(PenKind.BALLPOINT))
        assertEquals(PenLine.VARIABLE, Pens().lineOf(PenKind.PENCIL))
    }

    @Test
    fun `each of the two keeps its own kind of line`() {
        val pens = Pens().with(PenKind.BALLPOINT, PenLine.DOTTED).with(PenKind.PENCIL, PenLine.FIXED)

        assertEquals(PenLine.DOTTED, pens.lineOf(PenKind.BALLPOINT))
        assertEquals(PenLine.FIXED, pens.lineOf(PenKind.PENCIL))
    }

    @Test
    fun `a pen without kinds of line cannot be given one`() {
        assertThrows(IllegalArgumentException::class.java) { Pens().with(PenKind.BRUSH, PenLine.DASHED) }
    }

    @Test
    fun `a swelling line heeds how hard the pen pressed and a line of one thickness does not`() {
        assertEquals(pressed, ballpoint(PenLine.VARIABLE).pen(across, pressed).pressures)
        assertEquals(emptyList<Float>(), ballpoint(PenLine.FIXED).pen(across, pressed).pressures)
        val pencil = Pens(penType = PenKind.PENCIL).with(PenKind.PENCIL, PenLine.FIXED)
        assertEquals(emptyList<Float>(), pencil.pen(across, pressed).pressures)
    }

    @Test
    fun `a swelling ballpoint line is thicker where the pen pressed harder`() {
        val widths = ballpoint(PenLine.VARIABLE).pen(across, pressed).widths

        assertTrue(widths[0] < widths[1])
    }

    @Test
    fun `dashes and dots are one thickness however hard the pen pressed and say what they are`() {
        val dashed = ballpoint(PenLine.DASHED).pen(across, pressed)
        val dotted = ballpoint(PenLine.DOTTED).pen(across, pressed)

        assertEquals(PenLine.DASHED, dashed.dash)
        assertEquals(PenLine.DOTTED, dotted.dash)
        assertEquals(emptyList<Float>(), dashed.pressures)
        assertNull(ballpoint(PenLine.FIXED).pen(across).dash)
        assertNull(ballpoint(PenLine.VARIABLE).pen(across).dash)
    }

    @Test
    fun `a stroke is broken only into dashes or dots`() {
        assertThrows(IllegalArgumentException::class.java) {
            Stroke(across, ink, 0.01f, PenKind.BALLPOINT, dash = PenLine.FIXED)
        }
    }

    @Test
    fun `a whole line is drawn as the one piece it is`() {
        val line = Stroke(across, ink, 0.01f, PenKind.BALLPOINT)

        assertEquals(listOf(across), line.pieces(1f))
    }

    @Test
    fun `a dashed line is drawn four thicknesses at a time with three left out between`() {
        val line = Stroke(across, ink, 0.01f, PenKind.BALLPOINT, dash = PenLine.DASHED)

        val pieces = line.pieces(1f)

        // 0.8 long, in runs of 0.04 with 0.03 between: 0.1-0.14, 0.17-0.21, ...
        assertEquals(12, pieces.size)
        assertEquals(0.1f, pieces[0].first().x, 0.0001f)
        assertEquals(0.14f, pieces[0].last().x, 0.0001f)
        assertEquals(0.17f, pieces[1].first().x, 0.0001f)
        assertEquals(0.21f, pieces[1].last().x, 0.0001f)
        assertTrue(pieces.all { piece -> piece.all { it.y == 0.5f } })
        assertEquals(0.87f, pieces.last().first().x, 0.0001f)
        assertEquals(0.9f, pieces.last().last().x, 0.0001f, "the last dash ends where the line does")
    }

    @Test
    fun `a dotted line is drawn as dots two and a half thicknesses apart`() {
        val shorter = listOf(PagePoint(0.1f, 0.5f), PagePoint(0.89f, 0.5f))
        val line = Stroke(shorter, ink, 0.01f, PenKind.BALLPOINT, dash = PenLine.DOTTED)

        val pieces = line.pieces(1f)

        assertEquals(32, pieces.size)
        assertEquals(0.1f, pieces[0].first().x, 0.0001f)
        assertEquals(0.125f, pieces[1].first().x, 0.0001f)
        assertTrue(pieces.all { it.last().x - it.first().x < 0.002f }, "a dot is hardly longer than a point")
    }

    @Test
    fun `a dash goes round a corner and distance down a page is measured like distance across`() {
        val corner = listOf(PagePoint(0.1f, 0.1f), PagePoint(0.13f, 0.1f), PagePoint(0.13f, 0.5f))
        val line = Stroke(corner, ink, 0.01f, PenKind.BALLPOINT, dash = PenLine.DASHED)

        // On a page half as wide as it is tall, 0.005 of the height is 0.01 of the width.
        val first = line.pieces(0.5f).first()

        assertEquals(listOf(PagePoint(0.1f, 0.1f), PagePoint(0.13f, 0.1f)), first.take(2))
        assertEquals(0.13f, first.last().x, 0.0001f)
        assertEquals(0.105f, first.last().y, 0.0001f)
    }

    @Test
    fun `a dot of a line is its one piece`() {
        val dot = Stroke(listOf(PagePoint(0.3f, 0.3f)), ink, 0.01f, PenKind.BALLPOINT, dash = PenLine.DASHED)

        assertEquals(listOf(listOf(PagePoint(0.3f, 0.3f))), dot.pieces(1f))
    }

    @Test
    fun `a pencil marks as strongly as it is set, and at first three quarters`() {
        val red = InkColor(0xFFD32F2F.toInt())
        val first = Pens(penType = PenKind.PENCIL)
        val faint = first.with(PenKind.PENCIL, Nib(red, 12, 20))

        assertEquals(75, first.nibOf(PenKind.PENCIL).strength)
        assertEquals(InkColor(0x33D32F2F), faint.pen(across).color)
    }

    @Test
    fun `the kind of line survives being written down and read back with the other settings`() {
        val pens = Pens().with(PenKind.BALLPOINT, PenLine.DASHED).with(PenKind.PENCIL, PenLine.DOTTED)

        assertEquals(pens, decodedPens(pens.encoded()))
        assertEquals(Pens(), decodedPens(Pens().encoded()))
        assertEquals(PenLine.FIXED, decodedPens("line.BALLPOINT=WAVY").lineOf(PenKind.BALLPOINT))
        assertNull(decodedPens("line.BRUSH=DASHED").lineOf(PenKind.BRUSH), "a brush has no kinds of line")
    }

    @Test
    fun `a pen begins annotating by touching the page unless the reader switched that off, and the choice is kept`() {
        assertTrue(Pens().penStarts)
        assertTrue(decodedPens(Pens().encoded()).penStarts)
        assertEquals(false, decodedPens(Pens(penStarts = false).encoded()).penStarts)
        assertTrue(decodedPens("starts=perhaps").penStarts, "what is not understood is as at first")
    }

    @Test
    fun `a pen turns pages as a finger does unless the reader keeps it for writing, and the choice is kept`() {
        assertTrue(Pens().penTurns)
        assertTrue(decodedPens(Pens().encoded()).penTurns)
        assertEquals(false, decodedPens(Pens(penTurns = false).encoded()).penTurns)
        assertTrue(decodedPens(Pens(penStarts = false).encoded()).penTurns, "it is a choice of its own")
        assertTrue(decodedPens("turns=perhaps").penTurns, "what is not understood is as at first")
    }

    @Test
    fun `a pen goes back by a swipe from the side unless the reader refuses it that, and the choice is kept`() {
        assertTrue(Pens().penGoesBack)
        assertTrue(decodedPens(Pens().encoded()).penGoesBack)
        assertEquals(false, decodedPens(Pens(penGoesBack = false).encoded()).penGoesBack)
        assertTrue(decodedPens(Pens(penTurns = false).encoded()).penGoesBack, "it is a choice of its own")
        assertTrue(decodedPens("back=perhaps").penGoesBack, "what is not understood is as at first")
    }

    @Test
    fun `a dashed line waiting to be saved is read back dashed`() {
        val dashed = PageAnnotation.Ink(PageIndex(2), Stroke(across, ink, 0.01f, PenKind.PENCIL, dash = PenLine.DOTTED))
        val whole = PageAnnotation.Ink(PageIndex(2), Stroke(across, ink, 0.01f, PenKind.PENCIL))

        assertEquals(dashed, decodeAnnotation(PageIndex(2), encodeAnnotation(dashed)))
        assertEquals(whole, decodeAnnotation(PageIndex(2), encodeAnnotation(whole)))
    }

    @Test
    fun `a line restyled or moved stays the kind of line it was`() {
        val dashed = Stroke(across, ink, 0.01f, PenKind.BALLPOINT, dash = PenLine.DASHED)

        assertEquals(PenLine.DASHED, Pens().restyled(dashed).dash)
    }
}
