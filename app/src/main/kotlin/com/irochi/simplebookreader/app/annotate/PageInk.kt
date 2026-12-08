package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.ContentBounds
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

/**
 * Lies exactly over one page's picture. It shows what has been drawn on the page and not yet saved,
 * and while a tool is in hand it takes the reader's finger: drawing, erasing or pinning a note.
 * [part] is the part of the page the picture shows, so a touch lands on the right spot of the page.
 */
@Composable
fun PageInk(page: PageIndex, part: ContentBounds, ink: InkLayer, modifier: Modifier = Modifier) {
    var live by remember { mutableStateOf(emptyList<Offset>()) }
    val tool = ink.state.tool
    val place = PagePlacement(part)
    val finger = FingerOn(page, place, ink.actions)
    Canvas(
        modifier.pointerInput(tool, page, part) {
            when (tool) {
                Tool.NONE -> Unit
                Tool.NOTE -> detectTapGestures { finger.pinNote(it, size) }
                else -> trackFinger(
                    onMove = { spot ->
                        live = live + spot
                        if (tool == Tool.ERASER) finger.erase(spot, size)
                    },
                    onLift = {
                        finger.lift(tool, live, size)
                        live = emptyList()
                    },
                )
            }
        },
    ) {
        ink.state.drafts.pendingOn(page).forEach { draw(it, place) }
        if (tool == Tool.PEN || tool == Tool.HIGHLIGHTER) drawLine(live, styleOf(tool, place.pageWidth(size)))
    }
}

/** Turns what a finger does on one page's picture into requests about that page. */
private class FingerOn(private val page: PageIndex, private val place: PagePlacement, private val actions: InkActions) {
    fun pinNote(spot: Offset, picture: IntSize) = actions.askNote(page, place.onPage(spot, picture))

    fun erase(spot: Offset, picture: IntSize) =
        actions.eraseAt(page, place.onPage(spot, picture), place.aspect(picture))

    fun lift(tool: Tool, spots: List<Offset>, picture: IntSize) =
        finish(tool, page, spots.map { place.onPage(it, picture) }, actions)
}

/**
 * Follows one finger from the moment it touches until it lifts. The first spot is where it lands,
 * not where it has moved far enough to count as a drag, so a line starts exactly under the finger.
 */
private suspend fun PointerInputScope.trackFinger(onMove: (Offset) -> Unit, onLift: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        onMove(down.position)
        var stillDown = true
        while (stillDown) stillDown = followStep(down.id, onMove)
        onLift()
    }
}

/** Waits for the finger's next movement and reports it. False once the finger has lifted. */
private suspend fun AwaitPointerEventScope.followStep(finger: PointerId, onMove: (Offset) -> Unit): Boolean {
    val touch = awaitPointerEvent().changes.firstOrNull { it.id == finger }
    val down = touch?.pressed == true
    if (touch != null && down) {
        touch.consume()
        onMove(touch.position)
    }
    return down
}

/** What lifting the finger does with the points it passed through. */
private fun finish(tool: Tool, page: PageIndex, points: List<PagePoint>, actions: InkActions) {
    if (points.size < 2) return
    when (tool) {
        Tool.PEN -> actions.drew(PageAnnotation.Ink(page, PenStyles.pen(points)))
        Tool.HIGHLIGHTER -> actions.drew(PageAnnotation.Ink(page, PenStyles.highlighter(points)))
        Tool.TEXT_HIGHLIGHTER -> actions.markText(page, points.first(), points.last())
        else -> Unit
    }
}

/** Converts between spots on the picture and spots on the page it shows a part of. */
private class PagePlacement(private val part: ContentBounds) {
    fun onPage(spot: Offset, picture: IntSize) = PagePoint(
        (part.left + spot.x / picture.width * part.width).coerceIn(0f, 1f),
        (part.top + spot.y / picture.height * part.height).coerceIn(0f, 1f),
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
}

private class LineStyle(val color: Color, val width: Float)

private fun styleOf(tool: Tool, pageWidth: Float): LineStyle =
    if (tool == Tool.HIGHLIGHTER) {
        LineStyle(Color(PenStyles.HIGHLIGHT_COLOR.argb), PenStyles.HIGHLIGHTER_WIDTH * pageWidth)
    } else {
        LineStyle(Color(PenStyles.PEN_COLOR.argb), PenStyles.PEN_WIDTH * pageWidth)
    }

private fun DrawScope.draw(annotation: PageAnnotation, place: PagePlacement) {
    when (annotation) {
        is PageAnnotation.Ink -> drawLine(
            annotation.stroke.points.map { place.onPicture(it, size) },
            LineStyle(Color(annotation.stroke.color.argb), annotation.stroke.widthOfPage * place.pageWidth(size)),
        )
        is PageAnnotation.Highlight -> annotation.boxes.forEach { box ->
            val corner = place.onPicture(PagePoint(box.left, box.top), size)
            val opposite = place.onPicture(PagePoint(box.right, box.bottom), size)
            drawRect(Color(annotation.color.argb), corner, Size(opposite.x - corner.x, opposite.y - corner.y))
        }
        is PageAnnotation.Note -> {
            val sheet = NOTE_SHEET * place.pageWidth(size)
            drawRect(NOTE_YELLOW, place.onPicture(annotation.at, size), Size(sheet, sheet))
        }
    }
}

private fun DrawScope.drawLine(points: List<Offset>, style: LineStyle) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(path, style.color, style = StrokeStyle(style.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private const val NOTE_SHEET = 0.04f
private const val NOTE_YELLOW_ARGB = 0xFFFFD600
private val NOTE_YELLOW = Color(NOTE_YELLOW_ARGB)
