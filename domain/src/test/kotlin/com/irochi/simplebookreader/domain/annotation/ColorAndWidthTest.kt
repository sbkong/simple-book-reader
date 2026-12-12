package com.irochi.simplebookreader.domain.annotation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Picking colours by hand, and how thick each kind of pen draws along its line. */
class ColorAndWidthTest {
    private val black = InkColor(0xFF000000.toInt())

    private fun line(kind: PenKind, pressures: List<Float> = emptyList(), vararg points: PagePoint) =
        Stroke(points.toList(), black, 0.01f, kind, pressures)

    private fun p(x: Float, y: Float) = PagePoint(x, y)

    @Test
    fun `the six corners of the colour wheel are the six plain colours`() {
        assertEquals(solid(255, 0, 0), Hsv(0f, 1f, 1f).color())
        assertEquals(solid(255, 255, 0), Hsv(60f, 1f, 1f).color())
        assertEquals(solid(0, 255, 0), Hsv(120f, 1f, 1f).color())
        assertEquals(solid(0, 255, 255), Hsv(180f, 1f, 1f).color())
        assertEquals(solid(0, 0, 255), Hsv(240f, 1f, 1f).color())
        assertEquals(solid(255, 0, 255), Hsv(300f, 1f, 1f).color())
        assertEquals(solid(255, 0, 0), Hsv(360f, 1f, 1f).color(), "all the way round is red again")
    }

    @Test
    fun `less saturation is paler and less value is darker`() {
        assertEquals(solid(255, 255, 255), Hsv(200f, 0f, 1f).color())
        assertEquals(solid(0, 0, 0), Hsv(200f, 1f, 0f).color())
        assertEquals(solid(128, 128, 128), Hsv(0f, 0f, 0.5f).color())
        assertEquals(solid(255, 128, 128), Hsv(0f, 0.5f, 1f).color())
        assertEquals(solid(128, 0, 0), Hsv(0f, 1f, 0.5f).color())
        assertEquals(solid(255, 128, 0), Hsv(30f, 1f, 1f).color(), "halfway from red to yellow")
    }

    @Test
    fun `a colour is taken apart into hue, saturation and value and put together again`() {
        val colors =
            listOf(solid(20, 71, 255), solid(240, 128, 112), solid(0, 200, 30), solid(90, 10, 200), solid(7, 7, 7))
        colors.forEach {
            assertEquals(it, it.hsv().color(), it.hex())
        }
        assertEquals(Hsv(0f, 0f, 1f), solid(255, 255, 255).hsv(), "a grey has no hue")
        assertEquals(Hsv(0f, 0f, 0f), solid(0, 0, 0).hsv())
        assertEquals(120f, solid(0, 255, 0).hsv().hue)
        assertEquals(240f, solid(0, 0, 255).hsv().hue)
        assertEquals(300f, solid(255, 0, 255).hsv().hue)
        assertEquals(0.5f, solid(255, 128, 128).hsv().saturation, 0.01f)
        assertEquals(0.5f, solid(128, 0, 0).hsv().value, 0.01f)
    }

    @Test
    fun `a colour is told in red, green and blue and written as six letters and digits`() {
        val blue = InkColor(0xFF1447FF.toInt())

        assertEquals(listOf(20, 71, 255), listOf(blue.red, blue.green, blue.blue))
        assertEquals("1447FF", blue.hex())
        assertEquals("00000A", InkColor(0x5900000A).hex(), "how see-through it is does not show in the code")
        assertEquals(blue, colorOfHex("1447FF"))
        assertEquals(blue, colorOfHex(" #1447ff "))
        assertNull(colorOfHex("1447F"))
        assertNull(colorOfHex("1447FFF"))
        assertNull(colorOfHex("GGGGGG"))
    }

    @Test
    fun `the palettes are pages of eight solid colours`() {
        assertEquals(4, Palettes.INK.size)
        assertEquals(2, Palettes.TAPE.size)
        (Palettes.INK + Palettes.TAPE).forEach { page ->
            assertEquals(8, page.size)
            assertTrue(page.all { it.argb ushr 24 == 0xFF })
        }
        assertEquals(InkColor(0xFF1447FF.toInt()), Palettes.INK[0][5])
    }

    @Test
    fun `the grid of standard colours runs from white to black and from pale to dark round the wheel`() {
        val grid = Palettes.swatches()

        assertEquals(13, grid.size)
        assertTrue(grid.all { it.size == 13 })
        assertEquals(solid(255, 255, 255), grid.first().first())
        assertEquals(solid(0, 0, 0), grid.last().first())
        assertEquals(solid(128, 128, 128), grid[6].first())
        assertEquals(solid(255, 0, 0), grid[6][1], "the middle row holds the full colours")
        assertEquals(solid(0, 255, 0), grid[6][5])
        assertEquals(solid(0, 0, 255), grid[6][9])
        assertTrue(grid[0][1].green > 200 && grid[0][1].red == 255, "the top row is nearly white: ${grid[0][1].hex()}")
        val darkest = grid[12][1]
        assertTrue(darkest.red in 40..90 && darkest.green == 0, "the bottom row is nearly black: ${darkest.hex()}")
        assertTrue(grid[3][1].green > grid[5][1].green, "paler toward the top")
        assertTrue(grid[8][1].red > grid[10][1].red, "darker toward the bottom")
    }

    @Test
    fun `a fountain pen swells with pressure, a brush far more, a pencil and a ballpoint a little, a marker never`() {
        val pressed = listOf(0f, 0.5f, 1f)
        val along = arrayOf(p(0.1f, 0.1f), p(0.2f, 0.1f), p(0.3f, 0.1f))
        fun widths(kind: PenKind) = line(kind, pressed, *along).widths

        assertEquals(listOf(0.004f, 0.01f, 0.016f), widths(PenKind.PEN))
        assertEquals(0.0015f, widths(PenKind.BRUSH).first(), 0.00001f)
        assertEquals(0.024f, widths(PenKind.BRUSH).last(), 0.00001f)
        assertEquals(0.008f, widths(PenKind.PENCIL).first(), 0.00001f)
        assertEquals(0.0115f, widths(PenKind.PENCIL).last(), 0.00001f)
        assertEquals(0.007f, widths(PenKind.BALLPOINT).first(), 0.00001f)
        assertEquals(0.01f, widths(PenKind.BALLPOINT)[1], 0.00001f)
        assertEquals(0.013f, widths(PenKind.BALLPOINT).last(), 0.00001f)
        assertEquals(listOf(0.01f, 0.01f, 0.01f), widths(PenKind.MARKER))
        val byFinger = line(PenKind.PEN, emptyList(), *along).widths
        assertEquals(listOf(0.01f, 0.01f, 0.01f), byFinger, "a finger does not tell pressure")
        assertTrue(line(PenKind.PEN, pressed, *along).variesInWidth)
        assertFalse(line(PenKind.MARKER, pressed, *along).variesInWidth)
        assertFalse(line(PenKind.PEN, emptyList(), *along).variesInWidth)
    }

    @Test
    fun `a calligraphy pen is broad going down to the right and fine going up to the right`() {
        val down = line(PenKind.CALLIGRAPHY, emptyList(), p(0.1f, 0.1f), p(0.2f, 0.2f), p(0.3f, 0.3f)).widths
        val up = line(PenKind.CALLIGRAPHY, emptyList(), p(0.1f, 0.3f), p(0.2f, 0.2f), p(0.3f, 0.1f)).widths
        val level = line(PenKind.CALLIGRAPHY, emptyList(), p(0.1f, 0.2f), p(0.2f, 0.2f), p(0.3f, 0.2f)).widths
        val back = line(PenKind.CALLIGRAPHY, emptyList(), p(0.3f, 0.3f), p(0.2f, 0.2f), p(0.1f, 0.1f)).widths

        assertTrue(down.all { kotlin.math.abs(it - 0.015f) < 0.0001f }, "$down")
        assertTrue(up.all { kotlin.math.abs(it - 0.0025f) < 0.0001f }, "$up")
        assertTrue(level.all { it > 0.0105f && it < 0.012f }, "between the two along the page: $level")
        assertEquals(down.first(), back.first(), 0.0001f, "the same stroke the other way is as broad")
    }

    @Test
    fun `a calligraphy line that turns is broad where it runs one way and fine where it runs the other`() {
        val turning = line(PenKind.CALLIGRAPHY, emptyList(), p(0.1f, 0.1f), p(0.2f, 0.2f), p(0.3f, 0.1f), p(0.4f, 0.0f))

        assertTrue(turning.variesInWidth)
        assertTrue(turning.widths.first() > turning.widths.last())
        val dot = line(PenKind.CALLIGRAPHY, emptyList(), p(0.5f, 0.5f)).widths.single()
        assertEquals(0.01f * 0.7071f * 1.25f + 0.0025f, dot, 0.0002f)
    }
}
