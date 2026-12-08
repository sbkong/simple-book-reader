package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StrokePressureTest {
    private val page = PageIndex(2)
    private val black = InkColor(0xFF000000.toInt())
    private val points = listOf(PagePoint(0.1f, 0.2f), PagePoint(0.3f, 0.4f), PagePoint(0.5f, 0.6f))

    private fun pressed(vararg pressures: Float) = Stroke(points, black, 0.01f, PenKind.PEN, pressures.toList())

    @Test
    fun `a line that does not know how hard the pen pressed has one thickness all along`() {
        val plain = Stroke(points, black, 0.01f, PenKind.PEN)

        assertEquals(listOf(0.01f, 0.01f, 0.01f), plain.widths)
    }

    @Test
    fun `a harder press makes a thicker line and a medium press gives the pen's own thickness`() {
        val widths = pressed(0f, 0.5f, 1f).widths

        assertEquals(0.004f, widths[0], 0.00001f)
        assertEquals(0.01f, widths[1], 0.00001f)
        assertEquals(0.016f, widths[2], 0.00001f)
        assertTrue(widths[0] < widths[1] && widths[1] < widths[2])
    }

    @Test
    fun `pressure is given for every point or for none and stays between nothing and full`() {
        assertThrows(IllegalArgumentException::class.java) { pressed(0.5f, 0.5f) }
        assertThrows(IllegalArgumentException::class.java) { pressed(0.5f, 1.2f, 0.5f) }
        assertThrows(IllegalArgumentException::class.java) { pressed(-0.1f, 0.5f, 0.5f) }
    }

    @Test
    fun `how hard the pen pressed is kept when a line waits to be saved`() {
        val drawn = PageAnnotation.Ink(page, pressed(0.25f, 0.5f, 1f))

        val line = encodeAnnotation(drawn)

        assertTrue(line.endsWith("0.1,0.2,0.25 0.3,0.4,0.5 0.5,0.6,1.0"), line)
        assertEquals(drawn, decodeAnnotation(page, line))
    }

    @Test
    fun `a line saved before pressure existed is read as a line of one thickness`() {
        val read = decodeAnnotation(page, "I|-16777216|0.01|PEN|0.1,0.2 0.3,0.4") as PageAnnotation.Ink

        assertEquals(emptyList<Float>(), read.stroke.pressures)
        assertEquals(listOf(0.01f, 0.01f), read.stroke.widths)
    }

    @Test
    fun `a stored line whose pressure cannot be trusted is refused`() {
        assertNull(decodeAnnotation(page, "I|-16777216|0.01|PEN|0.1,0.2,0.5 0.3,0.4"), "pressure for some points only")
        assertNull(decodeAnnotation(page, "I|-16777216|0.01|PEN|0.1,0.2,1.5 0.3,0.4,0.5"), "pressure above full")
        val pen = "I|-16777216|0.01|PEN|"
        assertNull(decodeAnnotation(page, pen + "0.1,0.2,hard 0.3,0.4,0.5"), "pressure that is not a number")
        assertNull(decodeAnnotation(page, pen + "0.1,0.2,0.5,0.5 0.3,0.4,0.5,0.5"), "too many numbers")
    }

    @Test
    fun `two lines along the same path are the same line whatever the pressure`() {
        val light = PageAnnotation.Ink(page, pressed(0.1f, 0.1f, 0.1f))
        val asReadFromAFile = PageAnnotation.Ink(page, Stroke(points, black, 0.01f, PenKind.PEN))

        assertTrue(light.isSameAs(asReadFromAFile), "a file gives back the path, not the pressure")
    }
}
