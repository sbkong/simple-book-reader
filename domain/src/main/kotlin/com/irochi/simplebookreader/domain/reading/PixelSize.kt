package com.irochi.simplebookreader.domain.reading

import kotlin.math.min
import kotlin.math.roundToInt

data class PixelSize(val width: Int, val height: Int)

/** The largest size with the page's proportions that fits inside [box]. Never smaller than one pixel. */
fun fitInside(pageWidth: Float, pageHeight: Float, box: PixelSize): PixelSize {
    val scale = min(box.width / pageWidth, box.height / pageHeight)
    return PixelSize(
        width = (pageWidth * scale).roundToInt().coerceAtLeast(1),
        height = (pageHeight * scale).roundToInt().coerceAtLeast(1),
    )
}
