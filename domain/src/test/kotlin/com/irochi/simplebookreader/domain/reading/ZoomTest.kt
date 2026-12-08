package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ZoomTest {
    // A page drawn 600 x 900 in the middle of a 1000 x 1000 screen.
    private val content = PixelSize(600, 900)
    private val screen = PixelSize(1000, 1000)
    private val frame = ZoomFrame(content, screen)

    private fun assertZoom(scale: Float, panX: Float, panY: Float, actual: Zoom) {
        assertEquals(scale, actual.scale, 0.001f, "scale of $actual")
        assertEquals(panX, actual.panX, 0.01f, "panX of $actual")
        assertEquals(panY, actual.panY, 0.01f, "panY of $actual")
    }

    @Test
    fun `pinching at the centre of the screen enlarges the page in place`() {
        assertZoom(2f, 0f, 0f, Zoom.NONE.changedBy(Pinch(zoom = 2f), frame))
    }

    @Test
    fun `the point under the fingers stays under the fingers`() {
        // Fingers 100 px right of and 200 px below the centre: that point of the page must not move.
        val zoomed = Zoom.NONE.changedBy(Pinch(zoom = 2f, focusX = 100f, focusY = 200f), frame)

        assertZoom(2f, -100f, -200f, zoomed)
    }

    @Test
    fun `the point under the fingers also stays put when the page is already zoomed and dragged`() {
        val zoomed = Zoom(2f, 40f, -60f).changedBy(Pinch(zoom = 1.5f, focusX = 100f, focusY = 200f), frame)

        assertZoom(3f, 10f, -190f, zoomed)
    }

    @Test
    fun `zoom stops at four times and never goes below the fitted size`() {
        assertEquals(4f, Zoom.NONE.changedBy(Pinch(zoom = 10f), frame).scale)
        assertEquals(1f, Zoom(2f, 0f, 0f).changedBy(Pinch(zoom = 0.1f), frame).scale)
    }

    @Test
    fun `a page that fits cannot be dragged away`() {
        assertZoom(1f, 0f, 0f, Zoom.NONE.changedBy(Pinch(panX = 300f, panY = -300f), frame))
    }

    @Test
    fun `a zoomed page can be dragged only until its edge reaches the edge of the screen`() {
        // At 2x the page is 1200 x 1800: it overflows by 100 px on each side and 400 px above and below.
        val zoomed = Zoom(2f, 0f, 0f)

        assertZoom(2f, 60f, -150f, zoomed.changedBy(Pinch(panX = 60f, panY = -150f), frame))
        assertZoom(2f, 100f, 400f, zoomed.changedBy(Pinch(panX = 5000f, panY = 5000f), frame))
        assertZoom(2f, -100f, -400f, zoomed.changedBy(Pinch(panX = -5000f, panY = -5000f), frame))
    }

    @Test
    fun `zooming out brings a dragged page back inside the screen`() {
        val draggedToCorner = Zoom(2f, 100f, 400f)

        assertZoom(1f, 0f, 0f, draggedToCorner.changedBy(Pinch(zoom = 0.5f), frame))
    }

    @Test
    fun `fitting the width fills the screen across and starts at the top of the page`() {
        // 1000 / 600 = 1.667; the page becomes 1500 tall and overflows by 250 above and below.
        assertZoom(1000f / 600f, 0f, 250f, fitWidthZoom(frame))
    }

    @Test
    fun `a page already as wide as the screen is left alone when fitting the width`() {
        assertZoom(1f, 0f, 0f, fitWidthZoom(ZoomFrame(PixelSize(1000, 700), screen)))
    }

    @Test
    fun `a wide page is not enlarged beyond the zoom limit when fitting the width`() {
        assertEquals(4f, fitWidthZoom(ZoomFrame(PixelSize(100, 900), screen)).scale)
    }

    @Test
    fun `sideways drags move the page only when it is wider than the screen`() {
        assertFalse(Zoom.NONE.overflowsSideways(frame))
        assertFalse(fitWidthZoom(frame).overflowsSideways(frame), "exactly as wide as the screen")
        assertTrue(Zoom(2f, 0f, 0f).overflowsSideways(frame))
    }

    @Test
    fun `nothing can be zoomed before the page has a size`() {
        val empty = ZoomFrame(PixelSize(0, 0), screen)

        assertZoom(1f, 0f, 0f, Zoom.NONE.changedBy(Pinch(zoom = 3f, panX = 50f), empty))
        assertZoom(1f, 0f, 0f, fitWidthZoom(empty))
    }

    @Test
    fun `pages are drawn sharper when zoomed but never larger than the pixel budget`() {
        val box = PixelSize(1000, 1500)

        assertEquals(PixelSize(1000, 1500), sharpBox(box, zoomScale = 1f, maxPixels = 12_000_000))
        assertEquals(PixelSize(2000, 3000), sharpBox(box, zoomScale = 2f, maxPixels = 12_000_000))
        // 4x would need 24 megapixels; the budget allows a scale of sqrt(12 / 1.5) = 2.83.
        assertEquals(PixelSize(2828, 4243), sharpBox(box, zoomScale = 4f, maxPixels = 12_000_000))
        assertEquals(box, sharpBox(box, zoomScale = 3f, maxPixels = 100))
    }
}
