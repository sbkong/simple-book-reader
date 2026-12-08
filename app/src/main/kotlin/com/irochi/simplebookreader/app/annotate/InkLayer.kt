package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke

/** What drawing on a page can ask for. */
interface InkActions {
    fun drew(annotation: PageAnnotation)

    fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float)

    /** The reader dragged the text highlighter from one point to another. */
    fun markText(page: PageIndex, from: PagePoint, to: PagePoint)

    /** The reader tapped a spot to pin a note there. */
    fun askNote(page: PageIndex, at: PagePoint)
}

/** Everything the page area needs to show unsaved annotations and take new ones. */
class InkLayer(val state: DeskState, val actions: InkActions)

/** How each drawing tool marks the page. Widths are fractions of the page's width. */
object PenStyles {
    private const val NEAR_BLACK = 0xFF1A1A1A.toInt()

    /** Yellow at about a third strength: see-through, so text under it stays readable. */
    private const val SEE_THROUGH_YELLOW = 0x59FFEB3B
    val PEN_COLOR = InkColor(NEAR_BLACK)
    const val PEN_WIDTH = 0.004f
    val HIGHLIGHT_COLOR = InkColor(SEE_THROUGH_YELLOW)
    const val HIGHLIGHTER_WIDTH = 0.03f

    fun pen(points: List<PagePoint>) = Stroke(points, PEN_COLOR, PEN_WIDTH, PenKind.PEN)

    fun highlighter(points: List<PagePoint>) = Stroke(points, HIGHLIGHT_COLOR, HIGHLIGHTER_WIDTH, PenKind.HIGHLIGHTER)
}

/** Names UI tests use to find parts of the annotation tools. */
object AnnotateTags {
    const val TOGGLE = "annotate-toggle"
    const val UNDO = "annotate-undo"
    const val REDO = "annotate-redo"
    const val DONE = "annotate-done"
    const val NOTE_FIELD = "annotate-note-field"

    fun tool(tool: Tool) = "annotate-tool-${tool.name}"
}
