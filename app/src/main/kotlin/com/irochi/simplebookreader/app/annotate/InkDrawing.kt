package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

/** Converts between spots on the picture and spots on the page it shows a part of. */
internal class PagePlacement(private val part: ContentBounds) {
    /**
     * The spot of the page under a spot of the picture. A picture that has no size yet, as a page
     * still being drawn has none, gives the corner of the part shown rather than no point at all.
     */
    fun onPage(spot: Offset, picture: IntSize) = PagePoint(
        (part.left + spot.x / picture.width.coerceAtLeast(1) * part.width).coerceIn(0f, 1f),
        (part.top + spot.y / picture.height.coerceAtLeast(1) * part.height).coerceIn(0f, 1f),
    )

    fun onPicture(point: PagePoint, picture: Size) = Offset(
        (point.x - part.left) / part.width * picture.width,
        (point.y - part.top) / part.height * picture.height,
    )

    /** How wide the whole page would be at the picture's scale. */
    fun pageWidth(picture: Size): Float = picture.width / part.width

    fun pageWidth(picture: IntSize): Float = picture.width / part.width

    /** The page's width divided by its height. */
    fun aspect(picture: IntSize): Float = pageWidth(picture) / (picture.height / part.height)

    /** A move of so many pixels on the picture, as a move on the page. */
    fun moveOnPage(move: Offset, picture: IntSize) = Shift(
        move.x / picture.width.coerceAtLeast(1) * part.width,
        move.y / picture.height.coerceAtLeast(1) * part.height,
    )

    /** A move on the page, as so many pixels on the picture. */
    fun moveOnPicture(move: Shift, picture: Size) =
        Offset(move.dx / part.width * picture.width, move.dy / part.height * picture.height)
}

internal class LineStyle(val argb: Int, val width: Float) {
    val color: Color get() = Color(argb)
}

/**
 * How a colour is laid on the page. A see-through colour is a highlighter's: it multiplies with
 * what is under it, so paper takes the colour and letters stay as dark as they were, as they will
 * be once the line is saved into the book. An opaque colour simply covers.
 */
internal fun blendOf(color: Color): BlendMode = if (color.alpha < 1f) BlendMode.Multiply else BlendMode.SrcOver

internal fun styleOf(tool: Tool, pens: Pens, pageWidth: Float): LineStyle = when (tool) {
    Tool.HIGHLIGHTER -> LineStyle(pens.markerColor.argb, pens.markerWidthOfPage * pageWidth)
    Tool.TAPE -> pens.tape(ONE_SPOT).let { LineStyle(it.color.argb, it.widthOfPage * pageWidth) }
    else -> LineStyle(pens.penColor.argb, pens.penWidthOfPage * pageWidth)
}

private val ONE_SPOT = listOf(PagePoint(0f, 0f))

internal fun DrawScope.draw(annotation: PageAnnotation, place: PagePlacement) {
    when (annotation) {
        is PageAnnotation.Ink -> drawStroke(annotation.stroke, place)
        is PageAnnotation.Highlight -> annotation.boxes.forEach { box ->
            val corner = place.onPicture(PagePoint(box.left, box.top), size)
            val opposite = place.onPicture(PagePoint(box.right, box.bottom), size)
            val color = Color(annotation.color.argb)
            drawRect(color, corner, Size(opposite.x - corner.x, opposite.y - corner.y), blendMode = blendOf(color))
        }
        is PageAnnotation.Note -> {
            val sheet = NOTE_SHEET * place.pageWidth(size)
            drawRect(NOTE_YELLOW, place.onPicture(annotation.at, size), Size(sheet, sheet))
        }
    }
}

/** A pen or highlighter line: one thickness all along, or thinner and thicker with the pen's pressure. */
private fun DrawScope.drawStroke(stroke: Stroke, place: PagePlacement) {
    val spots = stroke.points.map { place.onPicture(it, size) }
    val pageWidth = place.pageWidth(size)
    if (stroke.pressures.isEmpty()) {
        drawLine(spots, LineStyle(stroke.color.argb, stroke.widthOfPage * pageWidth))
    } else {
        // Drawn piece by piece, each as wide as the pen was between its two ends, as the saved file does.
        val color = Color(stroke.color.argb)
        val widths = stroke.widths
        for (end in 1 until spots.size) {
            val width = (widths[end - 1] + widths[end]) / 2 * pageWidth
            drawLine(color, spots[end - 1], spots[end], width, StrokeCap.Round)
        }
    }
}

/** The line a finger is drawing the ordinary way, in the style of the tool it is drawn with. */
internal fun DrawScope.drawLive(live: Pair<List<Offset>, Tool>?, pens: Pens, place: PagePlacement) {
    if (live != null) drawLine(live.first, styleOf(live.second, pens, place.pageWidth(size)))
}

internal fun DrawScope.drawLine(points: List<Offset>, style: LineStyle) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val line = StrokeStyle(style.width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(path, style.color, style = line, blendMode = blendOf(style.color))
}

private const val NOTE_SHEET = 0.04f

private const val NOTE_YELLOW_ARGB = 0xFFFFD600
private val NOTE_YELLOW = Color(NOTE_YELLOW_ARGB)
