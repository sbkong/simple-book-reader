package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.asOneStroke
import java.util.UUID
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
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
    val seat = seatOf(page)
    seat.place = place
    val across = Across(LocalPagesOnScreen.current, seat)
    val finger = FingerOn(page, place, ink, across)
    seat.linesOf = finger::linesOf
    // The surface draws only what it can draw as it will be kept: a pen's plain line. What marks is
    // multiplied with the page, a tape is a band, a broad nib is wide by the way it goes and a line
    // of dashes is broken: those are drawn the ordinary way, and look, while they are drawn, as
    // they will once they are kept.
    val hands = Hands(tool, ink.wet.takeIf { tool == Tool.PEN && drawnAsKeptBySurface(pens) })
    val drawn = ink.state.drafts.pending
    val begun = remember { mutableStateOf(emptyList<Offset>()) }
    val beginning = Beginning(finger, ink)
    val taps = Modifier.tapeTaps(active = tool == Tool.NONE, where = Triple(page, part, drawn), finger = finger)
    // First in line, so that it stays as it is while the others come and go with the tool: it is
    // in the middle of following the pen when the tool comes into hand.
    val first = modifier.onGloballyPositioned { seat.where = it }.penBegins(page to part, beginning, begun)
    Box(first.penErases(active = tool != Tool.NONE, onErase = finger::erase).then(taps).toolPointer(tool, pens)) {
        DryInk(Dry(shownHere(page, ink.state, dry), part, hands.ordinaryLine(live), linesOf = finger::linesOf))
        BegunLine(begun.value, beginning, place)
        LineFromBeside(across, place)
        FingerArea(hands.fingerTool, page to part, finger) { live = it }
        hands.wet?.let { WetArea(it, tool, finger, place) }
        Picking(across, place, ink)
    }
}

/** With the selection tool in hand, where lines are picked out and what is picked on this page is moved. */
@Composable
private fun BoxScope.Picking(across: Across, place: PagePlacement, ink: InkLayer) {
    val page = across.seat.page
    val selection = ink.state.selection
    val picked = selection?.takeIf { it.page == page }
    val beside = selection?.besideOn(page).orEmpty()
    if (ink.state.tool == Tool.SELECT) SelectionArea(SelectionOn(page, place, picked, ink, beside, across))
}

/** This page's place among the pages on the screen, held for as long as the page is shown. */
@Composable
private fun seatOf(page: PageIndex): PageOnScreen {
    val onScreen = LocalPagesOnScreen.current
    val seat = remember(page) { PageOnScreen(page) }
    DisposableEffect(onScreen, seat) {
        onScreen.put(seat)
        onDispose { onScreen.remove(seat) }
    }
    return seat
}

/** The pages on the screen and this page's place among them: what a line that leaves this page is handed to. */
internal class Across(val pages: PagesOnScreen, val seat: PageOnScreen) {
    /**
     * A line is being drawn on this page with [tool] and has come through [spots] so far, in this
     * page's pixels: the pages beside it show what runs over them. With no spots, it came to nothing.
     */
    fun grows(tool: Tool, spots: List<Offset>, pressures: List<Float> = emptyList()) {
        val line = GrowingLine(seat, tool, spots, pressures).takeIf { tool.drawsLines && spots.isNotEmpty() }
        pages.growing = line
    }

    /**
     * Where a spot given in this page's pixels lies: on this page, or once the finger has been
     * carried over the edge, on the page beside. So a tool that works where it touches works on
     * whatever page it is over.
     */
    fun under(spot: Offset, picture: IntSize): SpotOnPage =
        pages.beside(seat, spot) ?: SpotOnPage(seat.page, seat.place.onPage(spot, picture), seat.place.aspect(picture))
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
    fun ordinaryLine(live: List<Offset>): LiveLine? = when {
        wet != null -> null
        tool.drawsLines -> LiveLine(live, tool)
        // What is being marked is shown, while the pen moves, as a highlighter's line from where it
        // landed to where it is; the letters between are marked once it lifts.
        tool == Tool.TEXT_HIGHLIGHTER && live.size > 1 -> LiveLine(listOf(live.first(), live.last()), Tool.HIGHLIGHTER)
        else -> null
    }
}

/** Where the low-latency surface draws; a finished line is handed on as if a finger had drawn it. */
@Composable
private fun BoxScope.WetArea(wet: WetInk, tool: Tool, finger: FingerOn, place: PagePlacement) {
    var picture by remember { mutableStateOf(IntSize.Zero) }
    val paper = LocalPaper.current
    Box(Modifier.matchParentSize().onSizeChanged { picture = it }) {
        if (picture.width > 0) {
            val style = styleOf(tool, finger.pens, place.pageWidth(picture))
            val swell = swellOf(finger.pens)
            val argb = wetArgb(style.argb, paper)
            val look = WetLine(argb, style.width, seeThrough = false, pressure = swell != Swell.NONE, swell = swell)
            val line = look.copy(penOnly = finger.penAlone)
            wet(line, Modifier.matchParentSize()) { drawn ->
                if (drawn.lifted) {
                    finger.lift(tool, drawn, picture)
                } else {
                    finger.across.grows(tool, drawn.spots, drawn.pressures)
                }
            }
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
                        now.across.grows(tool, live)
                        now.touched(tool, Rubbing(spot, starts = live.size == 1), size)
                    },
                    onEnd = { lifted ->
                        // A line the page was moved out from under is not kept.
                        if (lifted) now.lift(tool, DrawnLine(live), size) else now.across.grows(tool, emptyList())
                        live = emptyList()
                        onLive(live)
                    },
                )
            }
        },
    )
}

private val FAMILIES = mapOf(Tool.HIGHLIGHTER to LineFamily.MARKER, Tool.TAPE to LineFamily.TAPE)

internal val Tool.drawsLines: Boolean get() = this == Tool.PEN || this == Tool.HIGHLIGHTER || this == Tool.TAPE

/** Turns what a finger does on one page's picture into requests about that page. */
internal class FingerOn(
    private val page: PageIndex,
    private val place: PagePlacement,
    private val ink: InkLayer,
    val across: Across,
) {
    val pens: Pens = ink.state.pens
    private val actions = ink.actions

    /** Only a pen draws: the reader set it so, or annotating began with the pen and fingers are left to turn pages. */
    val penAlone: Boolean get() = pens.penOnly || ink.pen.writesAlone

    /**
     * Whether a touch of this kind draws: any does, unless only a pen may. With a tool that lays a
     * line the ordinary way, a finger that is the hand resting beside the pen draws nothing either,
     * as on the surface the pen itself draws on.
     */
    fun draws(touch: PointerType): Boolean {
        val pen = touch == PointerType.Stylus || touch == PointerType.Eraser
        val resting = ink.state.tool.drawsLines && ink.pen.restsAsHand(pen)
        return (pen || !penAlone) && !resting
    }

    fun pinNote(spot: Offset, picture: IntSize) = actions.askNote(page, place.onPage(spot, picture))

    fun erase(rubbing: Rubbing, picture: IntSize) =
        across.under(rubbing.spot, picture).let { actions.eraseAt(it.page, it.at, it.aspect, rubbing.starts) }

    /** What a tool that works by touching lines does where the finger is: the eraser rubs, the style tool restyles. */
    fun touched(tool: Tool, rubbing: Rubbing, picture: IntSize) {
        when (tool) {
            Tool.ERASER -> erase(rubbing, picture)
            Tool.STYLE -> across.under(rubbing.spot, picture).let {
                ink.touchUps?.restyleAt(it.page, it.at, it.aspect, rubbing.starts)
            }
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
        across.pages.growing = null
        val first = drawn.spots.firstOrNull() ?: return
        // A mere touch on a tape turns the tape over, whatever is in hand; with the tape in hand a touch lays nothing.
        val touch = isTouch(drawn.spots, place.pageWidth(picture)) && (tool == Tool.TAPE || onTape(first, picture))
        when {
            touch -> flipTape(first, picture)
            tool == Tool.TEXT_HIGHLIGHTER -> markText(drawn, picture)
            else -> keep(across.pages.linesAcross(across.seat, tool, drawn).ifEmpty { linesOf(tool, drawn, picture) })
        }
    }

    /** The text highlighter marks the text between where it landed and where it lifted, on this page. */
    private fun markText(drawn: DrawnLine, picture: IntSize) {
        val onPage = partsInside(drawn, picture).firstOrNull()?.spots?.map { place.onPage(it, picture) }.orEmpty()
        if (onPage.size >= 2) actions.markTextAlong(page, thinned(onPage))
    }

    /** One line is drawn; the lines a stroke left on several pages are drawn together, and taken back together. */
    private fun keep(lines: List<PageAnnotation>) {
        if (lines.size == 1) {
            actions.drew(lines.single())
        } else if (lines.isNotEmpty()) {
            // Stretches of one stroke: they bear one name, so that whatever is done to one is done to all.
            actions.drewTogether(lines.asOneStroke(UUID.randomUUID().toString()))
        }
    }

    /**
     * What [tool] leaves on this page of a line given in this page's pixels: a line for each stretch
     * of it that lies on the page. A pen that ran off the page drew the rest on another, or on nothing.
     */
    fun linesOf(tool: Tool, drawn: DrawnLine, picture: IntSize): List<PageAnnotation> =
        partsInside(drawn, picture).mapNotNull { part ->
            val points = part.spots.map { place.onPage(it, picture) }
            val line = LinePoints(page, points, part.pressures, place.aspect(picture))
            // A line still being drawn is shown as it is drawn: it is made neat only once the pen has
            // lifted, or its beginning would be shown straight and then jump into its curve.
            if (points.size >= 2) lineOf(tool, line, pens, neaten = drawn.lifted) else null
        }
}

/** No more than [MOST_LOOKED_UP] of the points, evenly taken, with the first and the last among them. */
private fun thinned(points: List<PagePoint>): List<PagePoint> {
    val step = (points.size + MOST_LOOKED_UP - 1) / MOST_LOOKED_UP
    return points.filterIndexed { index, _ -> index % step == 0 || index == points.lastIndex }
}

/** Looking a point up in the book's text takes a moment; a line is looked up at no more points than this. */
private const val MOST_LOOKED_UP = 48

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
            // Every place the finger was since the last frame, not only the last: a fast curve stays a curve.
            touch.historical.forEach { onMove(it.position) }
            onMove(touch.position)
            Step.MOVED
        }
    }
}

/** A finished line in page terms: where it ran, how hard the pen pressed along it, and the page's shape. */
private class LinePoints(
    val page: PageIndex,
    val points: List<PagePoint>,
    val pressures: List<Float>,
    val pageAspect: Float,
)

/**
 * The line a tool that draws lines leaves of what was drawn; none for any other tool. A line the
 * reader's settings make into a neat shape or a straight line is kept as that, in one thickness
 * all along.
 */
private fun lineOf(tool: Tool, line: LinePoints, pens: Pens, neaten: Boolean): PageAnnotation? {
    val family = FAMILIES[tool] ?: LineFamily.PEN
    val neat = if (neaten) pens.neat(family, line.points, line.pageAspect) else line.points
    val pressures = if (neat === line.points) line.pressures else emptyList()
    val stroke = when (tool) {
        Tool.PEN -> pens.pen(neat, pressures)
        Tool.HIGHLIGHTER -> pens.highlighter(neat)
        Tool.TAPE -> pens.tape(neat)
        else -> null
    }
    return stroke?.let { PageAnnotation.Ink(line.page, it) }
}

