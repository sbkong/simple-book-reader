package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds

/**
 * The screen an EPUB's pages are on, [width] by [height] pixels, as the one page that is drawn on.
 * An EPUB has no pages of its own, so the screen stands for one. The page is three screens wide
 * and three tall with the screen in its middle: a line whose letter stands on the screen beside
 * this one, or one that reaches past the screen's edge once the text is set anew, still lies on it.
 */
data class InkScreen(val width: Float, val height: Float) {
    init {
        require(width > 0f && height > 0f) { "A screen has a size: $width x $height" }
    }

    /** The part of the page the screen shows: its middle. */
    val shown: ContentBounds get() = ContentBounds(ONE_SCREEN, ONE_SCREEN, 2 * ONE_SCREEN, 2 * ONE_SCREEN)

    /** Whether a line through [points] of the page is on the screen, some of it at least, not only beside it. */
    fun shows(points: List<PagePoint>): Boolean {
        val part = shown
        return points.any { it.x in part.left..part.right && it.y in part.top..part.bottom }
    }

    /** The point of the page at a pixel of the screen or beside it; null for one more than a screen away. */
    fun onPage(x: Float, y: Float): PagePoint? {
        val across = (x + width) / (SCREENS * width)
        val down = (y + height) / (SCREENS * height)
        return if (across in 0f..1f && down in 0f..1f) PagePoint(across, down) else null
    }

    /** The pixel at a point of the page, counted from the screen's top left corner: off the screen for most of it. */
    fun pixelOf(point: PagePoint): Pair<Float, Float> =
        Pair(point.x * SCREENS * width - width, point.y * SCREENS * height - height)

    /** So many pixels as a share of the page's width, which is how a stroke's thickness is told. */
    fun widthOfPage(pixels: Float): Float = pixels / (SCREENS * width)

    /** A share of the page's width in pixels. */
    fun pixelsWide(widthOfPage: Float): Float = widthOfPage * SCREENS * width

    companion object {
        /** The one page an EPUB's screen is. */
        val PAGE = PageIndex(0)
        const val SCREENS = 3
        private const val ONE_SCREEN = 1f / SCREENS
    }
}
