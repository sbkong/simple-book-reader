package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.reading.ContentBounds

/**
 * Lies exactly over one page's picture. It shows what has been drawn on the page and not yet saved,
 * and while a tool is in hand it takes the reader's finger: drawing, erasing or pinning a note.
 * [part] is the part of the page the picture shows, so a touch lands on the right spot of the page.
 */
@Composable
fun PageInk(
    page: PageIndex,
    part: ContentBounds,
    ink: InkLayer,
    modifier: Modifier = Modifier,
    dry: Boolean = true,
) {
    var live by remember { mutableStateOf(emptyList<Offset>()) }
    val tool = ink.state.tool
    val place = PagePlacement(part)
    val pens = ink.state.pens
    val finger = FingerOn(page, place, ink, pens)
    val hands = Hands(tool, ink.wet.takeIf { tool.drawsLines })
    val drawn = ink.state.drafts.pending
    val begun = remember { mutableStateOf(emptyList<Offset>()) }
    val beginning = Beginning(finger, ink)
    val taps = Modifier.tapeTaps(active = tool == Tool.NONE, where = Triple(page, part, drawn), finger = finger)
    // First in line, so that it stays as it is while the others come and go with the tool: it is
    // in the middle of following the pen when the tool comes into hand.
    val first = modifier.penBegins(page to part, beginning, begun)
    Box(first.penErases(active = tool != Tool.NONE, onErase = finger::erase).then(taps)) {
        DryInk(Dry(shownHere(page, ink.state, dry), part, hands.ordinaryLine(live)), pens)
        BegunLine(begun.value, beginning, place)
        FingerArea(hands.fingerTool, page to part, finger) { live = it }
        hands.wet?.let { WetArea(it, tool, finger, place) }
        Picking(page, place, ink)
    }
}

/** With the selection tool in hand, where lines are picked out and what is picked on this page is moved. */
@Composable
private fun BoxScope.Picking(page: PageIndex, place: PagePlacement, ink: InkLayer) {
    val picked = ink.state.selection?.takeIf { it.page == page }
    if (ink.state.tool == Tool.SELECT) SelectionArea(SelectionOn(page, place, picked, ink))
}

/**
 * While no tool is in hand, a tap on a tape turns the tape over; a tap anywhere else is left for
 * whoever turns pages and shows the bars.
 */
private fun Modifier.tapeTaps(active: Boolean, where: Any, finger: FingerOn): Modifier =
    if (!active) {
        this
    } else {
        pointerInput(where) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (finger.onTape(down.position, size)) {
                    down.consume()
                    waitForUpOrCancellation()?.let { up ->
                        up.consume()
                        finger.flipTape(down.position, size)
                    }
                }
            }
        }
    }

/**
 * Who takes the pen for the tool in hand: the low-latency surface takes the pen and the
 * highlighter when there is one, and the ordinary way takes everything else.
 */
private class Hands(private val tool: Tool, val wet: WetInk?) {

    /** The tool the ordinary way works with; none while the surface has the pen. */
    val fingerTool: Tool = if (wet == null && tool != Tool.SELECT) tool else Tool.NONE

    /** The line a finger is drawing the ordinary way, if that is what is happening. */
    fun ordinaryLine(live: List<Offset>): Pair<List<Offset>, Tool>? =
        if (wet == null && tool.drawsLines) live to tool else null
}

/** Where the low-latency surface draws; a finished line is handed on as if a finger had drawn it. */
@Composable
private fun BoxScope.WetArea(wet: WetInk, tool: Tool, finger: FingerOn, place: PagePlacement) {
    var picture by remember { mutableStateOf(IntSize.Zero) }
    val paper = LocalPaper.current
    Box(Modifier.matchParentSize().onSizeChanged { picture = it }) {
        if (picture.width > 0) {
            val style = styleOf(tool, finger.pens, place.pageWidth(picture))
            val pressed = tool == Tool.PEN && finger.pens.pen(TWO_SPOTS, HALF_PRESSED).pressures.isNotEmpty()
            val look = WetLine(wetArgb(style.argb, paper), style.width, tool == Tool.HIGHLIGHTER, pressed)
            val line = look.copy(penOnly = finger.penAlone)
            wet(line, Modifier.matchParentSize()) { drawn -> finger.lift(tool, drawn, picture) }
        }
    }
}

/** Takes the finger for the tools the ordinary way: every tool without a low-latency surface. */
@Composable
private fun BoxScope.FingerArea(
    tool: Tool,
    where: Pair<PageIndex, ContentBounds>,
    finger: FingerOn,
    onLive: (List<Offset>) -> Unit,
) {
    var live by remember { mutableStateOf(emptyList<Offset>()) }
    // The pens as they are set when the finger lifts, not as they were when it first touched this page.
    val now by rememberUpdatedState(finger)
    Box(
        Modifier.matchParentSize().pointerInput(tool, where) {
            when (tool) {
                Tool.NONE -> Unit
                Tool.NOTE -> detectTapGestures { now.pinNote(it, size) }
                else -> trackFinger(
                    takes = { now.draws(it.type) },
                    onMove = { spot ->
                        live = live + spot
                        onLive(live)
                        now.touched(tool, Rubbing(spot, starts = live.size == 1), size)
                    },
                    onEnd = { lifted ->
                        // A line the page was moved out from under is not kept.
                        if (lifted) now.lift(tool, DrawnLine(live), size)
                        live = emptyList()
                        onLive(live)
                    },
                )
            }
        },
    )
}

private val FAMILIES = mapOf(Tool.HIGHLIGHTER to LineFamily.MARKER, Tool.TAPE to LineFamily.TAPE)
private val TWO_SPOTS = listOf(PagePoint(0f, 0f), PagePoint(1f, 1f))
private const val HALF = 0.5f
private val HALF_PRESSED = listOf(HALF, HALF)

internal val Tool.drawsLines: Boolean get() = this == Tool.PEN || this == Tool.HIGHLIGHTER || this == Tool.TAPE

/** Turns what a finger does on one page's picture into requests about that page. */
private class FingerOn(
    private val page: PageIndex,
    private val place: PagePlacement,
    private val ink: InkLayer,
    val pens: Pens,
) {
    private val actions = ink.actions

    /** Only a pen draws: the reader set it so, or annotating began with the pen and fingers are left to turn pages. */
    val penAlone: Boolean get() = pens.penOnly || ink.pen.writesAlone

    /** Whether a touch of this kind draws: any does, unless only a pen may. */
    fun draws(touch: PointerType): Boolean = !penAlone || touch == PointerType.Stylus || touch == PointerType.Eraser

    fun pinNote(spot: Offset, picture: IntSize) = actions.askNote(page, place.onPage(spot, picture))

    fun erase(rubbing: Rubbing, picture: IntSize) =
        actions.eraseAt(page, place.onPage(rubbing.spot, picture), place.aspect(picture), rubbing.starts)

    /** What a tool that works by touching lines does where the finger is: the eraser rubs, the style tool restyles. */
    fun touched(tool: Tool, rubbing: Rubbing, picture: IntSize) {
        val at = place.onPage(rubbing.spot, picture)
        when (tool) {
            Tool.ERASER -> erase(rubbing, picture)
            Tool.STYLE -> ink.touchUps?.restyleAt(page, at, place.aspect(picture), rubbing.starts)
            else -> Unit
        }
    }

    /** Whether a tape lies under the spot. A page still being drawn has no picture yet, and so no tape to touch. */
    fun onTape(spot: Offset, picture: IntSize): Boolean {
        val drawn = picture.width > 0 && picture.height > 0
        return drawn && ink.touchUps?.tapeAt(page, place.onPage(spot, picture), place.aspect(picture)) == true
    }

    fun flipTape(spot: Offset, picture: IntSize) {
        ink.touchUps?.flipTapeAt(page, place.onPage(spot, picture), place.aspect(picture))
    }

    /**
     * The finger or the pen has lifted. A line becomes what the tool draws; a mere touch with the
     * tape in hand turns over the tape touched.
     */
    fun lift(tool: Tool, drawn: DrawnLine, picture: IntSize) {
        val first = drawn.spots.firstOrNull() ?: return
        // A mere touch on a tape turns the tape over, whatever is in hand; with the tape in hand a touch lays nothing.
        val touch = isTouch(drawn.spots, place.pageWidth(picture)) && (tool == Tool.TAPE || onTape(first, picture))
        if (touch) flipTape(first, picture) else partsInside(drawn, picture).forEach { keep(tool, it, picture) }
    }

    /** Keeps a stretch of a line that lies on this page; a pen that ran off the page drew the rest on nothing. */
    private fun keep(tool: Tool, part: DrawnLine, picture: IntSize) {
        val points = part.spots.map { place.onPage(it, picture) }
        if (points.size >= 2) {
            finish(tool, LinePoints(page, points, part.pressures, place.aspect(picture)), Drawing(actions, pens))
        }
    }
}

/**
 * A pen that touches a page being read begins annotating, if the reader wants that, and draws its
 * line. The surface that draws under the pen is not there yet when it lands, so this first line is
 * followed here and drawn the ordinary way; the pen's next line finds the surface in place.
 */
private class Beginning(private val finger: FingerOn, private val ink: InkLayer) {
    /**
     * The tool the pen's line is drawn with: the one annotating begins with. It is known before
     * the page has been told that annotating began, which a quick line is over before.
     */
    val tool: Tool get() = ink.state.tool.takeIf { it != Tool.NONE } ?: ink.state.startingTool
    val pens: Pens get() = ink.state.pens

    /**
     * The tip of a pen, with its button not held, on a page being read. A pen's eraser end or
     * held button means rubbing out, and a pen on a tape means turning the tape over.
     */
    fun takes(down: PointerInputChange, buttonHeld: Boolean, picture: IntSize): Boolean {
        val asked = ink.pen.onBegin != null && ink.state.tool == Tool.NONE && pens.penStarts
        val tip = down.type == PointerType.Stylus && !buttonHeld
        return asked && tip && !finger.onTape(down.position, picture)
    }

    fun begin() {
        ink.pen.onBegin?.invoke()
    }

    /** The line the pen drew while annotating began, kept if the tool that came into hand draws lines. */
    fun keep(drawn: DrawnLine, picture: IntSize) {
        if (tool.drawsLines) finger.lift(tool, drawn, picture)
    }
}

/**
 * Follows a pen that begins annotating by touching the page, and keeps the line it draws in [line]
 * while it draws. It is put on the page's layer itself, under everything else that takes touches.
 */
@Composable
private fun Modifier.penBegins(where: Any, beginning: Beginning, line: MutableState<List<Offset>>): Modifier {
    val now by rememberUpdatedState(beginning)
    return pointerInput(where) {
        trackFinger(
            takes = { now.takes(it, currentEvent.buttons.isPrimaryPressed, size) },
            onMove = { spot ->
                if (line.value.isEmpty()) now.begin()
                line.value += spot
            },
            onEnd = { lifted ->
                if (lifted) now.keep(DrawnLine(line.value), size)
                line.value = emptyList()
            },
        )
    }
}

/** The line of a pen that is beginning to annotate, drawn the ordinary way while it is drawn. */
@Composable
private fun BoxScope.BegunLine(line: List<Offset>, beginning: Beginning, place: PagePlacement) {
    Canvas(Modifier.matchParentSize()) {
        drawLive((line to beginning.tool).takeIf { beginning.tool.drawsLines }, beginning.pens, place)
    }
}

/**
 * Follows one finger from the moment it touches until it lifts. The first spot is where it lands,
 * not where it has moved far enough to count as a drag, so a line starts exactly under the finger.
 */
internal suspend fun PointerInputScope.trackFinger(
    takes: AwaitPointerEventScope.(PointerInputChange) -> Boolean = { true },
    onMove: (Offset) -> Unit,
    onEnd: (lifted: Boolean) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        // A touch that is not taken is left alone, for whoever else may want it, until it has lifted.
        if (!takes(down)) return@awaitEachGesture
        onMove(down.position)
        var step = Step.MOVED
        while (step == Step.MOVED) step = followStep(down.id, onMove)
        onEnd(step == Step.LIFTED)
    }
}

/** What the finger did next: moved on, lifted, or was taken away by a second finger moving the page. */
private enum class Step { MOVED, LIFTED, TAKEN }

/** Waits for the finger's next movement and reports it. */
private suspend fun AwaitPointerEventScope.followStep(finger: PointerId, onMove: (Offset) -> Unit): Step {
    val touch = awaitPointerEvent().changes.firstOrNull { it.id == finger }
    return when {
        // Whoever sees touches first has kept this one: two fingers are moving the page.
        touch?.isConsumed == true -> Step.TAKEN
        touch?.pressed != true -> Step.LIFTED
        else -> {
            touch.consume()
            onMove(touch.position)
            Step.MOVED
        }
    }
}

/** Where a finished line is reported, and the pens it was drawn with. */
private class Drawing(val actions: InkActions, val pens: Pens)

/** A finished line in page terms: where it ran, how hard the pen pressed along it, and the page's shape. */
private class LinePoints(
    val page: PageIndex,
    val points: List<PagePoint>,
    val pressures: List<Float>,
    val pageAspect: Float,
)

/**
 * What lifting the finger does with the line it drew. A line the reader's settings make into a
 * neat shape or a straight line is kept as that, in one thickness all along.
 */
private fun finish(tool: Tool, line: LinePoints, with: Drawing) {
    val actions = with.actions
    val pens = with.pens
    val family = FAMILIES[tool] ?: LineFamily.PEN
    val neat = pens.neat(family, line.points, line.pageAspect)
    val pressures = if (neat === line.points) line.pressures else emptyList()
    when (tool) {
        Tool.PEN -> actions.drew(PageAnnotation.Ink(line.page, pens.pen(neat, pressures)))
        Tool.HIGHLIGHTER -> actions.drew(PageAnnotation.Ink(line.page, pens.highlighter(neat)))
        Tool.TAPE -> actions.drew(PageAnnotation.Ink(line.page, pens.tape(neat)))
        Tool.TEXT_HIGHLIGHTER -> actions.markText(line.page, line.points.first(), line.points.last())
        else -> Unit
    }
}

