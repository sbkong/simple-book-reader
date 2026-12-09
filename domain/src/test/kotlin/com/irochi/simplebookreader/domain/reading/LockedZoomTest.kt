package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LockedZoomTest {
    private val layout = ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT)
    private val frame = ZoomFrame(content = PixelSize(600, 800), screen = PixelSize(600, 800))

    @Test
    fun `a book with a locked zoom shows every page that way`() {
        val locked = Zoom(scale = 2f, panX = 100f, panY = -50f)

        assertEquals(locked, layout.copy(lockedZoom = locked).zoomOn(frame))
        val fittingWidthToo = layout.copy(lockedZoom = locked, fit = PageFit.WIDTH)
        assertEquals(locked, fittingWidthToo.zoomOn(frame), "the lock wins over the fit")
    }

    @Test
    fun `without a lock the page is shown as the chosen fit has it`() {
        val narrow = ZoomFrame(content = PixelSize(300, 800), screen = PixelSize(600, 800))

        assertEquals(Zoom.NONE, layout.zoomOn(narrow))
        assertEquals(fitWidthZoom(narrow), layout.copy(fit = PageFit.WIDTH).zoomOn(narrow))
    }

    @Test
    fun `a locked place further out than this screen can show is brought back to its edge`() {
        // Twice enlarged, the page reaches 300 past the screen on each side and 400 above and below.
        val farOut = Zoom(scale = 2f, panX = 900f, panY = -900f)

        assertEquals(Zoom(2f, 300f, -400f), layout.copy(lockedZoom = farOut).zoomOn(frame))
    }
}
