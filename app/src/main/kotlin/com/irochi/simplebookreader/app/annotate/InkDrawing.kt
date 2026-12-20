package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageBox
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.pieces
import com.irochi.simplebookreader.domain.reading.ContentBounds

/** Converts between spots on the picture and spots on the page it shows a part of. */
internal class PagePlacement(
    private val part: ContentBounds,
    /** How what marks, a highlighter's line or marked text, is laid on what is under it. */
    val marks: BlendMode = BlendMode.Multiply,
) {
    /** How a line of [kind] is laid on the page: what marks as this page has it, anything else simply covers. */
    fun blendOf(kind: PenKind): BlendMode = if (kind.family == LineFamily.MARKER) marks else BlendMode.SrcOver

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

    /** A box on the page as it stands on the picture. */
    fun onPicture(box: PageBox, picture: Size) =
        Rect(onPicture(PagePoint(box.left, box.top), picture), onPicture(PagePoint(box.right, box.bottom), picture))

    /** How wide the whole page would be at the picture's scale. */
    fun pageWidth(picture: Size): Float = picture.width / part.width

    fun pageWidth(picture: IntSize): Float = picture.width / part.width

    /** The page's width divided by its height. */
    fun aspect(picture: IntSize): Float = pageWidth(picture) / (picture.height / part.height)

    fun aspect(picture: Size): Float = pageWidth(picture) / (picture.height / part.height)

    /** A move of so many pixels on the picture, as a move on the page. */
    fun moveOnPage(move: Offset, picture: IntSize) = Shift(
        move.x / picture.width.coerceAtLeast(1) * part.width,
        move.y / picture.height.coerceAtLeast(1) * part.height,
    )

    /** A move on the page, as so many pixels on the picture. */
    fun moveOnPicture(move: Shift, picture: Size) =
        Offset(move.dx / part.width * picture.width, move.dy / part.height * picture.height)
}

/**
 * How a line of one thickness is drawn: its colour, its width in pixels, round or square ends,
 * and how it is laid on the page.
 */
internal class LineStyle(
    val argb: Int,
    val width: Float,
    val cap: StrokeCap = StrokeCap.Round,
    val blend: BlendMode = BlendMode.SrcOver,
) {
    val color: Color get() = Color(argb)
}

/**
 * How a line of [kind] is laid on the page. A highlighter's multiplies with what is under it, so
 * paper takes the colour and letters stay as dark as they were, however strongly it marks: a
 * highlighter never hides what it marks. Any other line simply covers.
 */
internal fun blendOf(kind: PenKind): BlendMode =
    if (kind.family == LineFamily.MARKER) BlendMode.Multiply else BlendMode.SrcOver

/** The style of the line [tool] draws as the pens are set, on a page [pageWidth] pixels wide. */
internal fun styleOf(tool: Tool, pens: Pens, pageWidth: Float): LineStyle {
    val line = when (tool) {
        Tool.HIGHLIGHTER -> pens.highlighter(ONE_SPOT)
        Tool.TAPE -> pens.tape(ONE_SPOT)
        else -> pens.pen(ONE_SPOT)
    }
    return LineStyle(line.color.argb, line.widthOfPage * pageWidth, capOf(line.kind), blendOf(line.kind))
}

/** The highlighter with the flat tip and the tape end squarely; every other line ends round. */
internal fun capOf(kind: PenKind): StrokeCap =
    if (kind == PenKind.HIGHLIGHTER || kind == PenKind.TAPE) StrokeCap.Butt else StrokeCap.Round

private val ONE_SPOT = listOf(PagePoint(0f, 0f))

internal fun DrawScope.draw(annotation: PageAnnotation, place: PagePlacement) {
    when (annotation) {
        is PageAnnotation.Ink -> drawStroke(annotation.stroke, place)
        is PageAnnotation.Highlight -> annotation.boxes.forEach { box ->
            val corner = place.onPicture(PagePoint(box.left, box.top), size)
            val opposite = place.onPicture(PagePoint(box.right, box.bottom), size)
            val color = Color(annotation.color.argb)
            val size = Size(opposite.x - corner.x, opposite.y - corner.y)
            drawRect(color, corner, size, blendMode = place.marks)
        }
        is PageAnnotation.Note -> {
            val sheet = NOTE_SHEET * place.pageWidth(size)
            drawRect(NOTE_YELLOW, place.onPicture(annotation.at, size), Size(sheet, sheet))
        }
    }
}

/**
 * A drawn line. A tape is a band, plain or printed. Any other line is one thickness all along, or
 * thinner and thicker as its kind makes it: with the pen's pressure, or with the slant of a broad nib.
 */
private fun DrawScope.drawStroke(stroke: Stroke, place: PagePlacement) {
    val spots = stroke.points.map { place.onPicture(it, size) }
    val pageWidth = place.pageWidth(size)
    when {
        stroke.kind == PenKind.TAPE -> drawTape(Band(stroke, spots, stroke.widthOfPage * pageWidth))
        stroke.dash != null -> drawBroken(stroke, place)
        stroke.variesInWidth -> drawSwelling(stroke, spots, place)
        // One thickness all along, which for a slanted nib is not the pen's own but what its slant makes of it.
        else -> drawLine(spots, styleOf(stroke, stroke.widths.first() * pageWidth, place))
    }
}

/** The style of a line that is [width] pixels wide all along. */
private fun styleOf(stroke: Stroke, width: Float, place: PagePlacement) =
    LineStyle(stroke.color.argb, width, capOf(stroke.kind), place.blendOf(stroke.kind))

/** A line of dashes or dots, drawn a piece at a time; round ends make a dot of a piece hardly longer than a point. */
private fun DrawScope.drawBroken(stroke: Stroke, place: PagePlacement) {
    val wide = stroke.widthOfPage * place.pageWidth(size)
    val style = LineStyle(stroke.color.argb, wide, blend = place.blendOf(stroke.kind))
    stroke.pieces(place.aspect(size)).forEach { piece -> drawLine(piece.map { place.onPicture(it, size) }, style) }
}

/** Drawn piece by piece, each as wide as the line is between its two ends, as a written copy has it. */
private fun DrawScope.drawSwelling(stroke: Stroke, spots: List<Offset>, place: PagePlacement) {
    val color = Color(stroke.color.argb)
    val widths = stroke.widths
    val pageWidth = place.pageWidth(size)
    for (end in 1 until spots.size) {
        val width = (widths[end - 1] + widths[end]) / 2 * pageWidth
        drawLine(color, spots[end - 1], spots[end], width, StrokeCap.Round, blendMode = place.blendOf(stroke.kind))
    }
}

internal fun DrawScope.drawLine(points: List<Offset>, style: LineStyle) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val line = StrokeStyle(style.width, cap = style.cap, join = StrokeJoin.Round)
    drawPath(path, style.color, style = line, blendMode = style.blend)
}

private const val NOTE_SHEET = 0.04f

private const val NOTE_YELLOW_ARGB = 0xFFFFD600
private val NOTE_YELLOW = Color(NOTE_YELLOW_ARGB)
