package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TapeAndToolsTest {
    private val page = PageIndex(0)
    private val points = listOf(PagePoint(0.1f, 0.2f), PagePoint(0.6f, 0.2f))
    private val red = InkColor(0xFFD32F2F.toInt())
    private val green = InkColor(0xFF388E3C.toInt())
    private val plain = Pens(more = MoreTools(tapePattern = null))
    private val pen = PageAnnotation.Ink(page, Pens().pen(points))
    private val marker = PageAnnotation.Ink(page, Pens().highlighter(points))
    private val tape = PageAnnotation.Ink(page, plain.tape(points))
    private val marked =
        PageAnnotation.Highlight(page, listOf(ContentBounds(0.3f, 0.3f, 0.5f, 0.35f)), InkColor(0x59FFEB3B))
    private val note = PageAnnotation.Note(page, PagePoint(0.4f, 0.4f), "note")

    @Test
    fun `a plain tape is a broad solid band in its own colour`() {
        val band = plain.with(PenKind.TAPE, Nib(red, 20)).tape(points)

        assertEquals(PenKind.TAPE, band.kind)
        assertEquals(red, band.color)
        assertEquals(0.022f, band.widthOfPage, 0.00001f)
        assertNull(band.pattern)
        assertTrue(band.covers)
        assertEquals(0.055f, plain.tape(points).widthOfPage, 0.00001f, "at first the tape is of size 50")
    }

    @Test
    fun `a printed tape carries its pattern and is of the pattern's ground colour`() {
        val printed = Pens(more = MoreTools(tapePattern = TapePattern.HEARTS))
        val band = printed.with(PenKind.TAPE, Nib(red, 20)).tape(points)

        assertEquals(TapePattern.HEARTS, band.pattern)
        assertEquals(InkColor(TapePattern.HEARTS.ground), band.color)
        assertTrue(band.covers)
        assertEquals(TapePattern.CROSSES, Pens().tape(points).pattern, "at first the tape is printed with crosses")
    }

    @Test
    fun `a tape turned over shows what is under it and turned over again covers it`() {
        val shown = tape.stroke.flipped()

        assertFalse(shown.covers)
        assertEquals(InkColor(0x40F8C9A8), shown.color, "the same colour, faint")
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
    fun `a tape's pattern is written down with it and read back`() {
        val printed = PageAnnotation.Ink(page, Pens(more = MoreTools(tapePattern = TapePattern.DOTS)).tape(points))

        assertEquals(printed, decodeAnnotation(page, encodeAnnotation(printed)))
        assertEquals(tape, decodeAnnotation(page, encodeAnnotation(tape)))
        assertTrue(encodeAnnotation(printed).contains("TAPE:DOTS"))
        assertTrue(encodeAnnotation(tape).contains("|TAPE|"))
        val unknown = encodeAnnotation(printed).replace("DOTS", "TARTAN")
        val read = decodeAnnotation(page, unknown) as PageAnnotation.Ink
        assertNull(read.stroke.pattern, "an unknown pattern is a plain tape")
    }

    @Test
    fun `every kind of line is written down and read back as the kind it was`() {
        PenKind.entries.forEach { kind ->
            val line = PageAnnotation.Ink(page, Stroke(points, red, 0.01f, kind))
            assertEquals(line, decodeAnnotation(page, encodeAnnotation(line)), kind.name)
        }
    }

    @Test
    fun `the eraser can be told to take only highlighting or only tapes`() {
        val round = PageAnnotation.Ink(page, Pens(markerType = PenKind.MARKER).highlighter(points))
        val all = listOf(pen, marker, round, tape, marked, note)

        assertEquals(all, all.filter(Erasable.ALL::takes))
        assertEquals(listOf(marker, round, marked), all.filter(Erasable.HIGHLIGHTER::takes))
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
    fun `the colours picked last are remembered, the newest first and never more than seven`() {
        val tools = (1..9).fold(MoreTools()) { kept, shade -> kept.chose(InkColor(shade)) }

        assertEquals((9 downTo 3).map(::InkColor), tools.recent)
        assertEquals(InkColor(5), tools.chose(InkColor(5)).recent.first(), "one picked again moves to the front")
        assertEquals(7, tools.chose(InkColor(5)).recent.size)
        assertEquals(emptyList<InkColor>(), MoreTools().recent)
    }

    @Test
    fun `one quick colour is changed and the others stay`() {
        val tools = MoreTools()

        val changed = tools.withQuick(1, red)

        assertEquals(listOf(tools.quick[0], red, tools.quick[2]), changed.quick)
        assertEquals(tools.quick, tools.withQuick(7, red).quick, "there is no eighth quick colour")
    }

    @Test
    fun `a pen is kept as a favourite once, the oldest goes when there are ten, and one can be let go`() {
        val first = FavoritePen(PenKind.PEN, Nib(red, 10))
        val tools = MoreTools().keeping(first).keeping(first)
        assertEquals(listOf(first), tools.favorites)

        val full = (1..9).fold(tools) { kept, size -> kept.keeping(FavoritePen(PenKind.BRUSH, Nib(red, size))) }
        assertEquals(9, full.favorites.size)
        assertFalse(first in full.favorites, "the oldest made room")
        assertEquals(FavoritePen(PenKind.BRUSH, Nib(red, 9)), full.favorites.last())

        assertEquals(emptyList<FavoritePen>(), tools.dropping(first).favorites)
        assertEquals(tools.favorites, tools.dropping(FavoritePen(PenKind.PENCIL, Nib(red, 1))).favorites)
    }

    @Test
    fun `the style tool gives a line its colour and size and leaves it the kind of line it was`() {
        val pens = Pens(more = MoreTools(style = Nib(green, 32)))

        val styledPen = pens.restyled(pen.stroke)
        val styledMarker = pens.restyled(marker.stroke)

        assertEquals(green, styledPen.color)
        assertEquals(0.008f, styledPen.widthOfPage, 0.00001f)
        assertEquals(PenKind.PEN, styledPen.kind)
        assertEquals(InkColor(0x59388E3C), styledMarker.color, "a highlighter line stays see-through")
        assertEquals(0.0192f, styledMarker.widthOfPage, 0.00001f)
        assertNull(pens.restyled(Pens().tape(points)).pattern, "a restyled tape is of the plain colour it was given")
    }

    @Test
    fun `a tool is switched on or off among those that straighten or fit to text`() {
        val on = emptySet<LineFamily>().with(LineFamily.PEN, true).with(LineFamily.TAPE, true)

        assertEquals(setOf(LineFamily.PEN, LineFamily.TAPE), on)
        assertEquals(setOf(LineFamily.TAPE), on.with(LineFamily.PEN, false))
        assertEquals(on, on.with(LineFamily.MARKER, false))
    }

    @Test
    fun `a line is kept as drawn unless the reader asked for neat shapes or straight lines of that tool`() {
        val nearlyStraight = (0..10).map { k -> PagePoint(0.1f + 0.06f * k, 0.3f + 0.002f * sin(k.toFloat())) }
        val ends = listOf(nearlyStraight.first(), nearlyStraight.last())
        val wave = (0..40).map { k -> PagePoint(0.1f + 0.02f * k, 0.5f + 0.1f * sin(k * 0.8f)) }
        val ring = (0..40).map { k ->
            PagePoint(0.5f + 0.2f * cos(2 * PI * k / 40).toFloat(), 0.5f + 0.2f * sin(2 * PI * k / 40).toFloat())
        }
        val pensStraight = Pens(more = MoreTools(straight = setOf(LineFamily.PEN)))

        assertEquals(nearlyStraight, Pens().neat(LineFamily.PEN, nearlyStraight, 1f))
        assertEquals(ends, pensStraight.neat(LineFamily.PEN, nearlyStraight, 1f))
        val byMarker = pensStraight.neat(LineFamily.MARKER, nearlyStraight, 1f)
        assertEquals(nearlyStraight, byMarker, "only the pens were asked for")
        assertEquals(ends, Pens(more = MoreTools(shapes = true)).neat(LineFamily.TAPE, nearlyStraight, 1f))
        val everything = Pens(more = MoreTools(straight = LineFamily.entries.toSet(), shapes = true))
        assertEquals(wave, everything.neat(LineFamily.PEN, wave, 1f))
        assertEquals(ring, pensStraight.neat(LineFamily.PEN, ring, 1f), "only straight lines were asked for")
        assertEquals(49, Pens(more = MoreTools(shapes = true)).neat(LineFamily.PEN, ring, 1f).size, "a neat circle")
    }
}
