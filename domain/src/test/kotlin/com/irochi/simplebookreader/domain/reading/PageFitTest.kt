package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PageFitTest {
    @Test
    fun `a tall page in a square box fills the height and keeps its proportions`() {
        assertEquals(PixelSize(533, 800), fitInside(400f, 600f, PixelSize(800, 800)))
    }

    @Test
    fun `a page in a narrow box fills the width`() {
        assertEquals(PixelSize(200, 300), fitInside(400f, 600f, PixelSize(200, 600)))
    }

    @Test
    fun `a page that already matches the box fills it exactly`() {
        assertEquals(PixelSize(400, 600), fitInside(400f, 600f, PixelSize(400, 600)))
    }

    @Test
    fun `a very long page still gets at least one pixel across`() {
        assertEquals(PixelSize(1, 100), fitInside(1f, 1000f, PixelSize(100, 100)))
    }
}
