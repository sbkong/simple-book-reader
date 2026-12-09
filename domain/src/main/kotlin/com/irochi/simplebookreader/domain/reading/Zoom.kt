package com.irochi.simplebookreader.domain.reading

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How far the page is enlarged beyond its fitted size and how far its centre has been dragged
 * from the centre of the screen, in pixels.
 */
data class Zoom(val scale: Float, val panX: Float, val panY: Float) {
    /** Applies a two-finger or one-finger gesture step, keeping the page within reach of the screen. */
    fun changedBy(pinch: Pinch, frame: ZoomFrame): Zoom {
        if (frame.isEmpty) return NONE
        val newScale = (scale * pinch.zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = newScale / scale
        // The page point under the fingers stays under the fingers while the scale changes.
        return Zoom(
            scale = newScale,
            panX = pinch.focusX - (pinch.focusX - panX) * ratio + pinch.panX,
            panY = pinch.focusY - (pinch.focusY - panY) * ratio + pinch.panY,
        ).keptOnScreen(frame)
    }

    /** True when the page is wider than the screen, so sideways drags should move it rather than turn it. */
    fun overflowsSideways(frame: ZoomFrame): Boolean = frame.content.width * scale > frame.screen.width + ROUNDING

    /** The same zoom, moved no further than where an edge of the page meets the edge of the screen. */
    fun keptOnScreen(frame: ZoomFrame): Zoom {
        val reachX = frame.reach(frame.content.width, frame.screen.width, scale)
        val reachY = frame.reach(frame.content.height, frame.screen.height, scale)
        return copy(panX = panX.coerceIn(-reachX, reachX), panY = panY.coerceIn(-reachY, reachY))
    }

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 4f
        private const val ROUNDING = 0.5f

        /** The page as fitted: not enlarged, centred. */
        val NONE = Zoom(MIN_SCALE, 0f, 0f)
    }
}

/** One step of a touch gesture: [zoom] is the change in finger spread, the focus is measured from the screen centre. */
data class Pinch(
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val focusX: Float = 0f,
    val focusY: Float = 0f,
)

/** The fitted size of what is on screen (one page or two facing pages) and the size of the screen area. */
data class ZoomFrame(val content: PixelSize, val screen: PixelSize) {
    val isEmpty: Boolean get() = content.width < 1 || content.height < 1

    /** How far the centre can be dragged before an edge of the content would leave the edge of the screen. */
    internal fun reach(contentSide: Int, screenSide: Int, scale: Float): Float =
        max(0f, (contentSide * scale - screenSide) / 2)
}

/** The zoom at which the content is as wide as the screen, showing its top. */
fun fitWidthZoom(frame: ZoomFrame): Zoom {
    if (frame.isEmpty) return Zoom.NONE
    val scale = (frame.screen.width.toFloat() / frame.content.width).coerceIn(Zoom.MIN_SCALE, Zoom.MAX_SCALE)
    return Zoom(scale, 0f, frame.reach(frame.content.height, frame.screen.height, scale))
}

/**
 * The size to draw a page at so it stays sharp when enlarged by [zoomScale], without the bitmap
 * holding more than [maxPixels].
 */
fun sharpBox(box: PixelSize, zoomScale: Float, maxPixels: Int): PixelSize {
    val affordable = sqrt(maxPixels.toFloat() / (box.width.toFloat() * box.height))
    val scale = max(1f, min(zoomScale, affordable))
    return PixelSize((box.width * scale).roundToInt(), (box.height * scale).roundToInt())
}
