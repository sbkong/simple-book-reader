package com.irochi.simplebookreader.app.annotate

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerType
import com.irochi.simplebookreader.app.common.onDarkPaper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.FavoritePen
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenLine
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.TapePattern
import com.irochi.simplebookreader.domain.annotation.hex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.Paper

/** What drawing on a page can ask for. */
interface InkActions {
    fun drew(annotation: PageAnnotation)

    /** Several lines were drawn in one go, as when a line crosses onto another page: one undo takes them all. */
    fun drewTogether(annotations: List<PageAnnotation>) = annotations.forEach(::drew)

    /** [starts] is true when the eraser has just touched down, and false while it moves on. */
    fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean)

    /** The reader dragged the text highlighter from one point to another. */
    fun markText(page: PageIndex, from: PagePoint, to: PagePoint)

    /**
     * The reader dragged the text highlighter [along] these points. The text it ran over is
     * marked, from the first letter met to the last, even where the line began before the text
     * or ran on past it.
     */
    fun markTextAlong(page: PageIndex, along: List<PagePoint>) = markText(page, along.first(), along.last())

    /**
     * The boxes around the text a line [along] these points runs over: what [markTextAlong] would
     * mark. It is asked while the line is drawn, to show what lifting now would mark.
     */
    suspend fun textAlong(page: PageIndex, along: List<PagePoint>): List<ContentBounds> = emptyList()

    /** The reader tapped a spot to pin a note there. */
    fun askNote(page: PageIndex, at: PagePoint)
}

/**
 * Everything the page area needs to show unsaved annotations and take new ones. With [wet], pen
 * and highlighter lines are drawn by the low-latency surface while the pen is down; without it
 * they are drawn the ordinary way, a frame behind the pen.
 */
class InkLayer(
    val state: DeskState,
    val actions: InkActions,
    val wet: WetInk? = null,
    /** Picks lines out and changes them; without it the selection tool does nothing. */
    val selecting: SelectionDesk? = null,
    /** Restyles lines and turns tapes over; without it those tools do nothing. */
    val touchUps: TouchUps? = null,
    val pen: PenHand = PenHand(),
) {
    /** Only a pen works the tools: the reader set it so, and fingers are left to turn and enlarge the pages. */
    val penAlone: Boolean get() = state.pens.penOnly || pen.writesAlone

    /**
     * Whether a touch of this kind works the tool in hand, whichever tool that is: a pen always
     * does, and a finger does unless only the pen may.
     */
    fun works(touch: PointerType): Boolean = touch == PointerType.Stylus || touch == PointerType.Eraser || !penAlone
}

/**
 * What a pen is to the page beyond a thing that draws. With [onBegin], a pen that touches a page
 * being read begins annotating, which [onBegin] does. While the pen [writesAlone], which is while
 * the reader has only the pen draw, a finger draws nothing and is left to turn and enlarge the pages.
 */
class PenHand(
    val writesAlone: Boolean = false,
    val onBegin: (() -> Unit)? = null,
    /**
     * Told of every touch that lands, a pen's or not, and says whether it is to be taken for the
     * hand resting beside a pen that is in use: the one judgement for every way a line is drawn.
     */
    val restsAsHand: (pen: Boolean) -> Boolean = { false },
)

/**
 * A line as the low-latency surface should draw it; [widthPx] is the width the pen is set to, on
 * screen. With [pressure], the line will be kept thinner and thicker by how hard the pen pressed:
 * as many times [widthPx] as [swell] says, from the lightest touch to the hardest press. With
 * [penOnly], a finger or a resting hand draws nothing.
 */
data class WetLine(
    val argb: Int,
    val widthPx: Float,
    val seeThrough: Boolean,
    val pressure: Boolean = false,
    val penOnly: Boolean = false,
    val swell: Swell = Swell.NONE,
)

/** How many times its set width a line is under the [lightest] touch and under the [hardest] press. */
data class Swell(val lightest: Float, val hardest: Float) {
    companion object {
        /** One width however hard the pen presses. */
        val NONE = Swell(1f, 1f)
    }
}

/**
 * A line from the surface: the spots the pen passed through, measured from the surface's top left
 * corner, and how hard the pen pressed at each (empty for a finger). While the pen is still down
 * the surface may tell the line as far as it has come, not [lifted]; such a line with no spots
 * says that the line came to nothing.
 */
class DrawnLine(val spots: List<Offset>, val pressures: List<Float> = emptyList(), val lifted: Boolean = true)

/** What a surface tells of a line still being drawn: where it has run so far, or nothing when it came to nothing. */
fun growingLine(spots: List<Offset>?, pressures: List<Float>? = null): DrawnLine =
    DrawnLine(spots.orEmpty(), pressures.orEmpty(), lifted = false)

/**
 * A surface laid over one page that draws [WetLine] under the pen and reports the line when the pen
 * lifts, and before that, if it can, as the line grows.
 */
typealias WetInk = @Composable (WetLine, Modifier, (DrawnLine) -> Unit) -> Unit

/**
 * The colour to draw with so the line looks, while it is being drawn, as it will once it is part
 * of the page: a dark page shows colours by its own rule, so the line is drawn in what that rule
 * makes of its colour.
 */
fun wetArgb(argb: Int, paper: Paper): Int = if (paper == Paper.DARK) onDarkPaper(argb) else argb

/** How each drawing tool marks the page. Widths are fractions of the page's width. */
object PenStyles {
    private const val NEAR_BLACK = 0xFF1A1A1A.toInt()

    /** Yellow at about a third strength: see-through, so text under it stays readable. */
    private const val SEE_THROUGH_YELLOW = 0x59FFEB3B
    val PEN_COLOR = InkColor(NEAR_BLACK)
    const val PEN_WIDTH = 0.004f
    val HIGHLIGHT_COLOR = InkColor(SEE_THROUGH_YELLOW)
    const val HIGHLIGHTER_WIDTH = 0.03f

    /** [pressures] says how hard the pen pressed at each point; empty draws one thickness. */
    fun pen(points: List<PagePoint>, pressures: List<Float> = emptyList()) =
        Stroke(points, PEN_COLOR, PEN_WIDTH, PenKind.PEN, pressures)

    fun highlighter(points: List<PagePoint>) = Stroke(points, HIGHLIGHT_COLOR, HIGHLIGHTER_WIDTH, PenKind.HIGHLIGHTER)
}

/** Names UI tests use to find parts of the annotation tools. */
object AnnotateTags {
    const val TOGGLE = "annotate-toggle"
    const val UNDO = "annotate-undo"
    const val REDO = "annotate-redo"
    const val DONE = "annotate-done"
    const val NOTE_FIELD = "annotate-note-field"
    const val ERASER_WHOLE = "annotate-eraser-whole"
    const val ERASER_PART = "annotate-eraser-part"
    const val TOOL_BOX = "annotate-tool-box"
    const val SHAPES = "annotate-shapes"
    const val STRAIGHT = "annotate-straight"
    const val ERASE_PAGE = "annotate-erase-page"
    const val SELECT_ALL = "annotate-select-all"
    const val SELECT_BOX = "annotate-select-box"
    const val SELECT_FREE = "annotate-select-free"
    const val SELECT_PARTLY = "annotate-select-partly"
    const val TAPES_LIFTED = "annotate-tapes-lifted"
    const val TAPES_CLEAR = "annotate-tapes-clear"
    const val SELECTION_BAR = "annotate-selection-bar"
    const val CUT = "annotate-cut"
    const val COPY = "annotate-copy"
    const val DELETE = "annotate-delete"
    const val PASTE = "annotate-paste"
    const val PASTE_AWAY = "annotate-paste-away"
    const val TRIAL_SHEET = "annotate-trial-sheet"
    const val KEPT_FROM_PAGE = "annotate-kept-from-page"
    const val TRIAL_CLEAR = "annotate-trial-clear"
    const val SELECTION_AREA = "annotate-selection-area"

    const val SETTINGS = "annotate-settings"
    const val SETTINGS_CLOSE = "annotate-settings-close"
    const val SETTINGS_SMALL = "annotate-settings-small"
    const val SETTINGS_BAR = "annotate-settings-bar"
    const val SMALL_PEN = "annotate-small-pen"
    const val SMALL_COLOR = "annotate-small-color"
    const val SMALL_SIZE = "annotate-small-size"
    const val SMALL_OF_SIZE = "annotate-small-of-size"
    const val SMALL_OF_STRENGTH = "annotate-small-of-strength"
    const val SMALL_FOLD = "annotate-small-fold"
    const val PALETTE = "annotate-palette"
    const val ANY_COLOR = "annotate-any-color"
    const val PICKER = "annotate-picker"
    const val PICKER_FREE = "annotate-picker-free"
    const val PICKER_GRID = "annotate-picker-grid"
    const val PICKER_FIELD = "annotate-picker-field"
    const val PICKER_DARKNESS = "annotate-picker-darkness"
    const val PICKER_NEW = "annotate-picker-new"
    const val PICKER_CODE = "annotate-picker-code"
    const val PICKER_DONE = "annotate-picker-done"
    const val FAVORITES = "annotate-favorites"
    const val FAVORITE_ADD = "annotate-favorite-add"
    const val SIZE = "annotate-size"
    const val STRENGTH = "annotate-strength"
    const val FIT_TEXT = "annotate-fit-text"
    const val TAPE_PLAIN = "annotate-tape-plain"
    const val TAPE_PRINTED = "annotate-tape-printed"
    const val TAPE_SAMPLE = "annotate-tape-sample"
    const val QUICK_SIZE = "annotate-quick-size"
    const val STYLE_SELECTION = "annotate-style-selection"

    fun quick(index: Int) = "annotate-quick-$index"

    fun palettePage(page: Int) = "annotate-palette-page-$page"

    fun line(line: PenLine) = "annotate-line-${line.name}"

    fun favoriteDrop(pen: FavoritePen) =
        "annotate-favorite-drop-${pen.kind.name}-${pen.nib.color.hex()}-${pen.nib.size}"

    fun kind(kind: PenKind) = "annotate-kind-${kind.name}"

    fun pattern(pattern: TapePattern) = "annotate-pattern-${pattern.name}"

    fun erases(name: String) = "annotate-erases-$name"

    fun tool(tool: Tool) = "annotate-tool-${tool.name}"

    fun color(name: String) = "annotate-color-$name"

    fun width(name: String) = "annotate-width-$name"
}
