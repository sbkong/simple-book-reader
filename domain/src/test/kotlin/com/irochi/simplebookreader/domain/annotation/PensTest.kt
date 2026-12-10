package com.irochi.simplebookreader.domain.annotation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PensTest {
    private val points = listOf(PagePoint(0.1f, 0.2f), PagePoint(0.3f, 0.4f))

    @Test
    fun `until the reader chooses, the pen is near black and the highlighter see-through yellow, both medium`() {
        val pens = Pens()

        assertEquals(Stroke(points, InkColor(0xFF1A1A1A.toInt()), 0.004f, PenKind.PEN), pens.pen(points))
        assertEquals(Stroke(points, InkColor(0x59FFEB3B), 0.03f, PenKind.HIGHLIGHTER), pens.highlighter(points))
        assertEquals(InkColor(0x59FFEB3B), pens.markerInk)
    }

    @Test
    fun `the pen draws in the colour and thickness chosen and keeps how hard it pressed`() {
        val pens = Pens(penColor = PenColor.RED, penWidth = PenWidth.THICK)

        val line = pens.pen(points, listOf(0.2f, 0.9f))

        assertEquals(InkColor(PenColor.RED.argb), line.color)
        assertEquals(0.008f, line.widthOfPage)
        assertEquals(listOf(0.2f, 0.9f), line.pressures)
        assertEquals(0.002f, Pens(penWidth = PenWidth.THIN).penWidthOfPage)
    }

    @Test
    fun `the highlighter marks in the colour and thickness chosen, apart from the pen's`() {
        val pens = Pens(penColor = PenColor.RED, markerColor = MarkerColor.PINK, markerWidth = PenWidth.THIN)

        val line = pens.highlighter(points)

        assertEquals(InkColor(MarkerColor.PINK.argb), line.color)
        assertEquals(0.02f, line.widthOfPage)
        assertEquals(PenKind.HIGHLIGHTER, line.kind)
        assertEquals(0.045f, Pens(markerWidth = PenWidth.THICK).markerWidthOfPage)
    }

    @Test
    fun `every pen colour covers what is under it and every highlighter colour lets it show`() {
        assertTrue(PenColor.entries.all { it.argb ushr ALPHA_SHIFT == OPAQUE })
        assertTrue(MarkerColor.entries.all { it.argb ushr ALPHA_SHIFT in 1 until HALF })
        assertEquals(PenColor.entries.size, PenColor.entries.map { it.argb }.toSet().size)
        assertEquals(MarkerColor.entries.size, MarkerColor.entries.map { it.argb }.toSet().size)
    }

    @Test
    fun `a thicker setting always draws a thicker line`() {
        val pen = PenWidth.entries.map { Pens(penWidth = it).penWidthOfPage }
        val marker = PenWidth.entries.map { Pens(markerWidth = it).markerWidthOfPage }

        assertEquals(pen.sorted(), pen)
        assertEquals(marker.sorted(), marker)
        assertTrue(marker.first() > pen.last(), "the thinnest highlighter is still wider than the thickest pen")
    }

    @Test
    fun `the choice is kept as text and read back the same`() {
        val chosen = Pens(PenColor.BLUE, PenWidth.THIN, MarkerColor.GREEN, PenWidth.THICK)

        assertTrue(chosen.encoded().startsWith("BLUE,THIN,GREEN,THICK,false,false,"), chosen.encoded())
        assertEquals(chosen, Pens.decoded(chosen.encoded()))
        assertEquals(Pens(), Pens.decoded(Pens().encoded()))
    }

    @Test
    fun `text that is not a choice gives the pens as they are at first`() {
        assertEquals(Pens(), Pens.decoded(null))
        assertEquals(Pens(), Pens.decoded(""))
        assertEquals(Pens(), Pens.decoded("BLUE,THIN,GREEN"))
        assertEquals(Pens(), Pens.decoded("TEAL,THIN,GREEN,THICK"))
        assertEquals(Pens(), Pens.decoded("BLUE,HUGE,GREEN,THICK"))
        assertEquals(Pens(), Pens.decoded("BLUE,THIN,TEAL,THICK"))
        assertEquals(Pens(), Pens.decoded("BLUE,THIN,GREEN,HUGE"))
    }

    private companion object {
        const val ALPHA_SHIFT = 24
        const val OPAQUE = 0xFF
        const val HALF = 0x80
    }

    @Test
    fun `the pen-only choice is kept and what was written before it existed lets any touch draw`() {
        val penOnly = Pens(penColor = PenColor.RED, penOnly = true)

        assertEquals(penOnly, Pens.decoded(penOnly.encoded()))
        assertEquals(Pens(penColor = PenColor.RED), Pens.decoded(Pens(penColor = PenColor.RED).encoded()))
        assertEquals(false, Pens.decoded("RED,THICK,PINK,THIN").penOnly)
        val before = Pens(PenColor.RED, PenWidth.THICK, MarkerColor.PINK, PenWidth.THIN)
        assertEquals(before, Pens.decoded("RED,THICK,PINK,THIN"))
        assertEquals(false, Pens.decoded("RED,THICK,PINK,THIN,maybe").penOnly)
        assertEquals(Pens(), Pens.decoded("RED,THICK,PINK,WIDE,true"), "a part that is not known gives the defaults")
    }

    @Test
    fun `how the eraser works is kept with the pens and what was written before it existed takes whole lines`() {
        val cutting = Pens(eraserCuts = true, penOnly = true)

        assertEquals(cutting, Pens.decoded(cutting.encoded()))
        assertEquals(false, Pens.decoded("BLUE,THIN,GREEN,THICK,true").eraserCuts)
        assertEquals(true, Pens.decoded("BLUE,THIN,GREEN,THICK,true").penOnly)
        assertEquals(true, Pens.decoded("BLUE,THIN,GREEN,THICK,false,true").eraserCuts)
    }
}
