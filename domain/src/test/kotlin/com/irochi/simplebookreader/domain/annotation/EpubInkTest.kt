package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.reading.EpubLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class EpubInkTest {
    private val place = EpubLocation("{\"href\":\"c1.xhtml\"}", 0.25f)
    private val blue = InkColor(0xFF1447FF.toInt())

    @Test
    fun `a line drawn on screen is measured from its letter in sizes of the text`() {
        val letter = LetterOnScreen(place, left = 100f, top = 200f, textSize = 20f)
        val through = listOf(100f to 200f, 140f to 190f, 60f to 230f)
        val drawn = DrawnOnScreen(through, blue, width = 4f, seeThrough = false)

        val ink = letter.tied(drawn, InkStamp("i1", at = 7))

        assertEquals("i1", ink.id)
        assertEquals(place, ink.location)
        assertEquals(listOf(InkSpot(0f, 0f), InkSpot(2f, -0.5f), InkSpot(-2f, 1.5f)), ink.spots)
        assertEquals(0.2f, ink.width, 0.0001f)
        assertEquals(blue, ink.color)
        assertEquals(7, ink.createdAt)
    }

    @Test
    fun `the letter a line is tied to is the one nearest the middle of what the line covers`() {
        val circle = DrawnOnScreen(listOf(10f to 40f, 50f to 20f, 90f to 40f, 50f to 80f), blue, 2f, seeThrough = true)

        assertEquals(50f to 50f, circle.middle)
        assertEquals(30f to 30f, DrawnOnScreen(listOf(30f to 30f), blue, 2f, false).middle)
    }

    @Test
    fun `the spots are kept as text to a hundredth of the text's size and read back`() {
        val spots = listOf(InkSpot(0f, 0f), InkSpot(1.234f, -0.5f), InkSpot(-12.006f, 3f))
        val ink = EpubInk("i", place, spots, blue, 0.1f, false, 1)

        assertEquals("0.00,0.00 1.23,-0.50 -12.01,3.00", ink.spotsEncoded())
        val back = EpubInk.spotsDecoded(ink.spotsEncoded())
        assertEquals(3, back.size)
        assertEquals(1.23f, back[1].x, 0.0001f)
        assertEquals(-0.5f, back[1].y, 0.0001f)
    }

    @Test
    fun `text that is not spots gives none and a damaged spot is left out`() {
        assertEquals(emptyList<InkSpot>(), EpubInk.spotsDecoded(""))
        assertEquals(listOf(InkSpot(1f, 2f)), EpubInk.spotsDecoded("1,2 x,3 4 5,"))
    }

    @Test
    fun `a line has spots and a thickness`() {
        assertThrows(IllegalArgumentException::class.java) { EpubInk("i", place, emptyList(), blue, 0.1f, false, 1) }
        val spot = listOf(InkSpot(0f, 0f))
        assertThrows(IllegalArgumentException::class.java) { EpubInk("i", place, spot, blue, 0f, false, 1) }
    }
}
