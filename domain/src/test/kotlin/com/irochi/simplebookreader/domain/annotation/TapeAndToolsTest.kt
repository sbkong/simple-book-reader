package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TapeAndToolsTest {
    private val page = PageIndex(0)
    private val points = listOf(PagePoint(0.1f, 0.2f), PagePoint(0.6f, 0.2f))
    private val pen = PageAnnotation.Ink(page, Pens().pen(points))
    private val marker = PageAnnotation.Ink(page, Pens().highlighter(points))
    private val tape = PageAnnotation.Ink(page, Pens().tape(points))
    private val marked =
        PageAnnotation.Highlight(page, listOf(ContentBounds(0.3f, 0.3f, 0.5f, 0.35f)), InkColor(0x59FFEB3B))
    private val note = PageAnnotation.Note(page, PagePoint(0.4f, 0.4f), "note")

    @Test
    fun `a tape is a broad solid band that covers what is under it`() {
        val band = Pens().tape(points)

        assertEquals(PenKind.TAPE, band.kind)
        assertEquals(InkColor(PenColor.ORANGE.argb), band.color)
        assertEquals(0.035f, band.widthOfPage)
        assertTrue(band.covers)
        assertEquals(0.02f, Pens(more = MoreTools(tapeWidth = PenWidth.THIN)).tape(points).widthOfPage)
        assertEquals(InkColor(PenColor.BLUE.argb), Pens(more = MoreTools(tapeColor = PenColor.BLUE)).tape(points).color)
    }

    @Test
    fun `a tape turned over shows what is under it and turned over again covers it`() {
        val shown = tape.stroke.flipped()

        assertFalse(shown.covers)
        assertEquals(InkColor(0x40F57C00), shown.color, "the same colour, faint")
        assertEquals(tape.stroke, shown.flipped())
        assertEquals(tape.copy(stroke = shown), tape.flipped())
    }

    @Test
    fun `only a tape can be turned over and only a tape covers`() {
        assertEquals(pen.stroke, pen.stroke.flipped())
        assertEquals(pen, pen.flipped())
        assertEquals(note, note.flipped())
        assertFalse(pen.stroke.covers, "a pen line is solid too, but it is not there to cover")
        assertTrue(tape.isTape)
        assertTrue(tape.flipped().isTape)
        assertFalse(pen.isTape)
        assertFalse(note.isTape)
    }

    @Test
    fun `the eraser can be told to take only highlighting or only tapes`() {
        val all = listOf(pen, marker, tape, marked, note)

        assertEquals(all, all.filter(Erasable.ALL::takes))
        assertEquals(listOf(marker, marked), all.filter(Erasable.HIGHLIGHTER::takes))
        assertEquals(listOf<PageAnnotation>(tape), all.filter(Erasable.TAPE::takes))
    }

    @Test
    fun `the tool box goes to the side nearest to where it was let go`() {
        assertEquals(BoxSide.LEFT, BoxSide.nearest(30f, 400f, 1000f, 800f))
        assertEquals(BoxSide.RIGHT, BoxSide.nearest(980f, 400f, 1000f, 800f))
        assertEquals(BoxSide.TOP, BoxSide.nearest(500f, 20f, 1000f, 800f))
        assertEquals(BoxSide.BOTTOM, BoxSide.nearest(500f, 790f, 1000f, 800f))
        assertEquals(BoxSide.BOTTOM, BoxSide.nearest(300f, 600f, 1000f, 800f), "200 from the bottom, 300 from the left")
        assertTrue(BoxSide.LEFT.upright && BoxSide.RIGHT.upright)
        assertFalse(BoxSide.TOP.upright || BoxSide.BOTTOM.upright)
    }

    @Test
    fun `the colour used last comes first among the quick colours and there stay three`() {
        val tools = MoreTools()
        assertEquals(listOf(PenColor.BLACK, PenColor.RED, PenColor.BLUE), tools.quick)

        assertEquals(listOf(PenColor.GREEN, PenColor.BLACK, PenColor.RED), tools.used(PenColor.GREEN).quick)
        val blueFirst = listOf(PenColor.BLUE, PenColor.BLACK, PenColor.RED)
        assertEquals(blueFirst, tools.used(PenColor.BLUE).quick, "one already there moves up")
        assertEquals(tools.quick, tools.used(PenColor.BLACK).quick)
    }

    @Test
    fun `choosing a pen colour also makes it the first quick colour`() {
        val pens = Pens().withPenColor(PenColor.PURPLE)

        assertEquals(PenColor.PURPLE, pens.penColor)
        assertEquals(PenColor.PURPLE, pens.more.quick.first())
    }

    @Test
    fun `the style tool gives a line its colour and thickness and leaves it the kind of line it was`() {
        val pens = Pens(more = MoreTools(styleColor = PenColor.GREEN, styleWidth = PenWidth.THICK))

        val styledPen = pens.restyled(pen.stroke)
        val styledMarker = pens.restyled(marker.stroke)

        assertEquals(InkColor(PenColor.GREEN.argb), styledPen.color)
        assertEquals(0.008f, styledPen.widthOfPage)
        assertEquals(PenKind.PEN, styledPen.kind)
        assertEquals(InkColor(0x59388E3C), styledMarker.color, "a highlighter line stays see-through")
        assertEquals(0.045f, styledMarker.widthOfPage)
    }

    @Test
    fun `every setting survives being written down and read back`() {
        val pens = Pens(
            penColor = PenColor.GREEN,
            eraserCuts = true,
            more = MoreTools(
                straight = true, shapes = true, erases = Erasable.TAPE, boxSelect = true, partly = false,
                tapeColor = PenColor.PURPLE, tapeWidth = PenWidth.THICK, styleColor = PenColor.BLUE,
                styleWidth = PenWidth.THIN, quick = listOf(PenColor.GREEN, PenColor.ORANGE, PenColor.BLACK),
                side = BoxSide.LEFT,
            ),
        )

        assertEquals(pens, Pens.decoded(pens.encoded()))
        assertEquals(Pens(), Pens.decoded(Pens().encoded()))
    }

    @Test
    fun `settings written before the other tools existed give those tools as the reader first finds them`() {
        val old = Pens.decoded("RED,THICK,PINK,THIN,true,true")

        val asWritten =
            Pens(PenColor.RED, PenWidth.THICK, MarkerColor.PINK, PenWidth.THIN, penOnly = true, eraserCuts = true)
        assertEquals(asWritten, old)
        assertEquals(MoreTools(), old.more)
    }

    @Test
    fun `a part that is no longer known falls back to its own default and the rest are kept`() {
        val tools = MoreTools.decoded("true,x,NOTHING,true,maybe,PUCE,WIDE,BLUE,THIN,RED/BLUE,UNDER".split(","))

        assertEquals(
            MoreTools(straight = true, boxSelect = true, styleColor = PenColor.BLUE, styleWidth = PenWidth.THIN),
            tools,
        )
        assertEquals(MoreTools(), MoreTools.decoded(emptyList()))
        assertEquals(BoxSide.RIGHT, MoreTools.decoded(MoreTools(side = BoxSide.RIGHT).encoded().split(",")).side)
    }

    @Test
    fun `a line is kept as drawn unless the reader asked for neat shapes or straight lines`() {
        val nearlyStraight = (0..10).map { k -> PagePoint(0.1f + 0.06f * k, 0.3f + 0.002f * sin(k.toFloat())) }
        val ends = listOf(nearlyStraight.first(), nearlyStraight.last())
        val wave = (0..40).map { k -> PagePoint(0.1f + 0.02f * k, 0.5f + 0.1f * sin(k * 0.8f)) }
        val ring = (0..40).map { k ->
            PagePoint(0.5f + 0.2f * cos(2 * PI * k / 40).toFloat(), 0.5f + 0.2f * sin(2 * PI * k / 40).toFloat())
        }

        assertEquals(nearlyStraight, Pens().neat(nearlyStraight, 1f))
        assertEquals(ends, Pens(more = MoreTools(straight = true)).neat(nearlyStraight, 1f))
        assertEquals(ends, Pens(more = MoreTools(shapes = true)).neat(nearlyStraight, 1f))
        assertEquals(wave, Pens(more = MoreTools(straight = true, shapes = true)).neat(wave, 1f))
        assertEquals(ring, Pens(more = MoreTools(straight = true)).neat(ring, 1f), "only straight lines were asked for")
        assertEquals(49, Pens(more = MoreTools(shapes = true)).neat(ring, 1f).size, "a neat circle")
    }
}
