package com.irochi.simplebookreader.domain.annotation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PensTest {
    private val points = listOf(PagePoint(0.1f, 0.2f), PagePoint(0.3f, 0.4f))
    private val red = InkColor(0xFFD32F2F.toInt())
    private val blue = InkColor(0xFF1447FF.toInt())

    @Test
    fun `until the reader chooses, the fountain pen is near black and the highlighter see-through yellow`() {
        val pens = Pens()

        assertEquals(Stroke(points, InkColor(0xFF1A1A1A.toInt()), 0.004f, PenKind.PEN), pens.pen(points))
        assertEquals(PenKind.HIGHLIGHTER, pens.highlighter(points).kind)
        assertEquals(InkColor(0x59FFEB3B), pens.highlighter(points).color, "35 in a hundred strong")
        assertEquals(0.03f, pens.highlighter(points).widthOfPage, 0.00001f)
        assertEquals(InkColor(0x59FFEB3B), pens.markerInk)
    }

    @Test
    fun `every kind of pen keeps its own colour and size`() {
        val pens = Pens().with(PenKind.BRUSH, Nib(red, 80)).with(PenKind.BALLPOINT, Nib(blue, 8))

        assertEquals(Nib(red, 80), pens.nibOf(PenKind.BRUSH))
        assertEquals(Nib(blue, 8), pens.nibOf(PenKind.BALLPOINT))
        assertEquals(Pens().nibOf(PenKind.PEN), pens.nibOf(PenKind.PEN), "the fountain pen is as it was")
        assertEquals(red, pens.copy(penType = PenKind.BRUSH).pen(points).color)
        assertEquals(0.02f, pens.copy(penType = PenKind.BRUSH).pen(points).widthOfPage, 0.00001f)
        assertEquals(blue, pens.copy(penType = PenKind.BALLPOINT).pen(points).color)
        assertEquals(0.002f, pens.copy(penType = PenKind.BALLPOINT).pen(points).widthOfPage, 0.00001f)
    }

    @Test
    fun `only the pens that answer to pressure keep how hard the pen pressed`() {
        val pressed = listOf(0.2f, 0.9f)
        fun with(kind: PenKind) = Pens(penType = kind).pen(points, pressed)

        assertEquals(pressed, with(PenKind.PEN).pressures)
        assertEquals(pressed, with(PenKind.BRUSH).pressures)
        assertEquals(pressed, with(PenKind.PENCIL).pressures)
        assertEquals(emptyList<Float>(), with(PenKind.BALLPOINT).pressures)
        assertEquals(emptyList<Float>(), with(PenKind.CALLIGRAPHY).pressures)
        assertEquals(PenKind.CALLIGRAPHY, with(PenKind.CALLIGRAPHY).kind)
    }

    @Test
    fun `a pencil marks as strongly as it is set and at first less solidly than ink`() {
        val pencil = Pens(penType = PenKind.PENCIL).with(PenKind.PENCIL, Nib(red, 12, 75)).pen(points)
        val ballpoint = Pens(penType = PenKind.BALLPOINT).with(PenKind.BALLPOINT, Nib(red, 12)).pen(points)

        assertEquals(InkColor(0xBFD32F2F.toInt()), pencil.color)
        assertEquals(red, ballpoint.color)
    }

    @Test
    fun `each highlighter has its own colour, size and strength, apart from the pens`() {
        val pens = Pens(markerType = PenKind.MARKER).with(PenKind.MARKER, Nib(red, 20, strength = 60))

        val line = pens.highlighter(points)

        assertEquals(PenKind.MARKER, line.kind)
        assertEquals(InkColor(0x99D32F2F.toInt()), line.color)
        assertEquals(0.012f, line.widthOfPage, 0.00001f)
        assertEquals(InkColor(0x99D32F2F.toInt()), pens.markerInk)
        val other = pens.copy(markerType = PenKind.HIGHLIGHTER).markerInk
        assertEquals(InkColor(0x59FFEB3B), other, "the other one is as it was")
        assertEquals(emptyList<Float>(), line.pressures)
    }

    @Test
    fun `a nib marks at full strength unless it is told otherwise and its numbers must make sense`() {
        assertEquals(red, Nib(red, 10).ink)
        assertEquals(InkColor(0x02D32F2F), Nib(red, 10, strength = 1).ink)
        assertEquals(InkColor(0x7FD32F2F), Nib(red, 10, strength = 50).ink)
        assertThrows(IllegalArgumentException::class.java) { Nib(red, 0) }
        assertThrows(IllegalArgumentException::class.java) { Nib(red, 101) }
        assertThrows(IllegalArgumentException::class.java) { Nib(red, 10, strength = 0) }
        assertEquals(1, Nib(red, 1).size)
        assertEquals(100, Nib(red, 100, strength = 100).strength)
    }

    @Test
    fun `a size is a share of the page's width that differs for pens, highlighters and tapes`() {
        assertEquals(0.0025f, Pens.widthOf(PenKind.PEN, 10), 0.000001f)
        assertEquals(0.0025f, Pens.widthOf(PenKind.BRUSH, 10), 0.000001f)
        assertEquals(0.006f, Pens.widthOf(PenKind.HIGHLIGHTER, 10), 0.000001f)
        assertEquals(0.006f, Pens.widthOf(PenKind.MARKER, 10), 0.000001f)
        assertEquals(0.011f, Pens.widthOf(PenKind.TAPE, 10), 0.000001f)
    }

    @Test
    fun `the kinds are five pens, two highlighters and the tape`() {
        assertEquals(
            listOf(PenKind.PEN, PenKind.CALLIGRAPHY, PenKind.BALLPOINT, PenKind.PENCIL, PenKind.BRUSH),
            PenKind.of(LineFamily.PEN),
        )
        assertEquals(listOf(PenKind.HIGHLIGHTER, PenKind.MARKER), PenKind.of(LineFamily.MARKER))
        assertEquals(listOf(PenKind.TAPE), PenKind.of(LineFamily.TAPE))
    }

    @Test
    fun `every setting survives being written down and read back`() {
        val pens = Pens(
            penType = PenKind.BRUSH,
            markerType = PenKind.MARKER,
            nibs = mapOf(
                PenKind.BRUSH to Nib(red, 77),
                PenKind.MARKER to Nib(blue, 33, 80),
                PenKind.TAPE to Nib(red, 9),
            ),
            penOnly = true,
            eraserCuts = true,
            more = MoreTools(
                straight = setOf(LineFamily.PEN, LineFamily.TAPE), fitText = setOf(LineFamily.MARKER), shapes = true,
                erases = Erasable.TAPE, boxSelect = true, partly = false, tapePattern = TapePattern.WAVES,
                style = Nib(blue, 44), quick = listOf(red, blue, red), quickSize = 25, recent = listOf(blue, red),
                favorites = listOf(FavoritePen(PenKind.PENCIL, Nib(red, 5)), FavoritePen(PenKind.PEN, Nib(blue, 60))),
                side = BoxSide.LEFT,
            ),
        )

        assertEquals(pens, decodedPens(pens.encoded()))
        assertEquals(Pens(), decodedPens(Pens().encoded()))
        val plain = Pens(more = MoreTools(tapePattern = null))
        assertEquals(plain, decodedPens(plain.encoded()))
    }

    @Test
    fun `text that is not a kept setting gives everything as the reader first finds it`() {
        assertEquals(Pens(), decodedPens(null))
        assertEquals(Pens(), decodedPens(""))
        assertEquals(Pens(), decodedPens("RED,THICK,PINK,THIN,true,true"), "what an earlier version kept is not read")
        assertEquals(Pens(), decodedPens("nonsense=;=x;;pen"))
    }

    @Test
    fun `a part that is not understood gives that one setting as at first and the rest are kept`() {
        val kept = "pen=QUILL;marker=PEN;only=true;cuts=maybe;straight=PEN+NOWHERE;shapes=true;erases=DUST;" +
            "pattern=PAISLEY;style=1/2;quick=1+2;qsize=500;recent=x+-65536;fav=PEN:1/2/3+QUILL:1/2/3+TAPE:1/2/3;" +
            "side=UNDER;nib.PEN=-65536/20/100;nib.BRUSH=oops;nib.TAPE=-1/0/50"

        val pens = decodedPens(kept)

        assertEquals(PenKind.PEN, pens.penType)
        assertEquals(PenKind.HIGHLIGHTER, pens.markerType, "a pen is not a highlighter")
        assertTrue(pens.penOnly)
        assertFalse(pens.eraserCuts)
        assertEquals(mapOf(PenKind.PEN to Nib(InkColor(-65536), 20)), pens.nibs)
        assertEquals(setOf(LineFamily.PEN), pens.more.straight)
        assertTrue(pens.more.shapes)
        assertEquals(Erasable.ALL, pens.more.erases)
        assertEquals(TapePattern.CROSSES, pens.more.tapePattern)
        assertEquals(MoreTools().style, pens.more.style)
        assertEquals(MoreTools().quick, pens.more.quick, "there are three quick colours or the first ones")
        assertEquals(MoreTools().quickSize, pens.more.quickSize)
        assertEquals(listOf(InkColor(-65536)), pens.more.recent)
        val onlyPens = listOf(FavoritePen(PenKind.PEN, Nib(InkColor(1), 2, 3)))
        assertEquals(onlyPens, pens.more.favorites, "only pens are kept as favourites")
        assertEquals(BoxSide.TOP, pens.more.side)
    }

    @Test
    fun `a nib is read only when it is a colour, a size and a strength a nib can have`() {
        assertEquals(Nib(InkColor(-1), 1, 1), nibOrNull("-1/1/1"))
        assertEquals(Nib(InkColor(7), 100, 100), nibOrNull("7/100/100"))
        assertNull(nibOrNull("7/0/100"))
        assertNull(nibOrNull("7/101/100"))
        assertNull(nibOrNull("7/50/0"))
        assertNull(nibOrNull("7/50/101"))
        assertNull(nibOrNull("7/50"))
        assertNull(nibOrNull("7/50/60/70"))
        assertNull(nibOrNull("x/50/60"))
        assertNull(nibOrNull(null))
    }
    @Test
    fun `where a page takes a share of the width, every line is that much thinner and tools reach less far`() {
        val onAPage = Pens()
        val onAScreen = onAPage.copy(pageShare = 0.25f)

        assertEquals(onAPage.pen(points).widthOfPage / 4, onAScreen.pen(points).widthOfPage, TINY)
        assertEquals(onAPage.highlighter(points).widthOfPage / 4, onAScreen.highlighter(points).widthOfPage, TINY)
        assertEquals(onAPage.tape(points).widthOfPage / 4, onAScreen.tape(points).widthOfPage, TINY)
        val drawn = onAPage.pen(points)
        assertEquals(onAPage.restyled(drawn).widthOfPage / 4, onAScreen.restyled(drawn).widthOfPage, TINY)
        assertEquals(0.02f, onAPage.reach(0.02f), TINY)
        assertEquals(0.005f, onAScreen.reach(0.02f), TINY)
        assertEquals(onAPage.pen(points).color, onAScreen.pen(points).color, "nothing else of a line is other")
    }


    private companion object {
        const val TINY = 0.000001f
    }
}
