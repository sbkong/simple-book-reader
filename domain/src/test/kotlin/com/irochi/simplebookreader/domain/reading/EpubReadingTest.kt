package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class EpubReadingTest {
    @Test
    fun `text starts at the book's own size, font and spacing`() {
        assertEquals(EpubTypography(100, EpubFont.PUBLISHER, LineSpacing.PUBLISHER), EpubTypography.DEFAULT)
    }

    @Test
    fun `text grows and shrinks in steps of ten percent`() {
        assertEquals(110, EpubTypography.DEFAULT.larger().fontSizePercent)
        assertEquals(90, EpubTypography.DEFAULT.smaller().fontSizePercent)
        assertEquals(EpubFont.SERIF, EpubTypography(100, EpubFont.SERIF, LineSpacing.WIDE).larger().font)
    }

    @Test
    fun `text stops growing at three times and stops shrinking at half size`() {
        assertEquals(300, EpubTypography(300, EpubFont.PUBLISHER, LineSpacing.PUBLISHER).larger().fontSizePercent)
        assertEquals(300, EpubTypography(295, EpubFont.PUBLISHER, LineSpacing.PUBLISHER).larger().fontSizePercent)
        assertEquals(50, EpubTypography(50, EpubFont.PUBLISHER, LineSpacing.PUBLISHER).smaller().fontSizePercent)
        assertEquals(50, EpubTypography(55, EpubFont.PUBLISHER, LineSpacing.PUBLISHER).smaller().fontSizePercent)
    }

    @Test
    fun `a text size outside the allowed range cannot exist`() {
        assertThrows(IllegalArgumentException::class.java) { EpubTypography(49, EpubFont.SERIF, LineSpacing.NORMAL) }
        assertThrows(IllegalArgumentException::class.java) { EpubTypography(301, EpubFont.SERIF, LineSpacing.NORMAL) }
    }

    @Test
    fun `a place in an EPUB shows how far through the book it is as a whole percentage`() {
        assertEquals(0, EpubLocation("{}", 0f).percent)
        assertEquals(37, EpubLocation("{}", 0.374f).percent)
        assertEquals(38, EpubLocation("{}", 0.375f).percent)
        assertEquals(100, EpubLocation("{}", 1f).percent)
    }

    @Test
    fun `a place in an EPUB needs an address and a progress between the start and the end`() {
        assertThrows(IllegalArgumentException::class.java) { EpubLocation(" ", 0.5f) }
        assertThrows(IllegalArgumentException::class.java) { EpubLocation("{}", -0.01f) }
        assertThrows(IllegalArgumentException::class.java) { EpubLocation("{}", 1.01f) }
    }
}
