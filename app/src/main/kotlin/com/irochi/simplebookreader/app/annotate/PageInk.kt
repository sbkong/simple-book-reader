package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.common.LocalPaper
import kotlinx.coroutines.delay
import com.irochi.simplebookreader.domain.PageIndex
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
fun PageInk(page: PageIndex, part: ContentBounds, ink: InkLayer, modifier: Modifier = Modifier) {
    var live by remember { mutableStateOf(emptyList<Offset>()) }
    val tool = ink.state.tool
    val place = PagePlacement(part)
    val pens = ink.state.pens
    val finger = FingerOn(page, place, ink.actions, pens)
    val lineTool = lastLineTool(tool)
    // Asked on every pass, not only when a line tool is down, so it sees the tool being picked up.
    val lingering = lingersAfter(tool.drawsLines)
    val hands = Hands(tool, ink.wet.takeIf { tool.drawsLines || lingering })
    Box(modifier) {
        DryInk(Dry(ink.state.drafts.pendingOn(page), place, hands.ordinaryLine(live)), pens)
        FingerArea(hands.fingerTool, page to part, finger) { live = it }
        hands.wet?.let { WetArea(it, lineTool, finger, place) }
    }
}

/** The pen or highlighter most recently in hand, which a line still on its way was drawn with. */
@Composable
private fun lastLineTool(tool: Tool): Tool {
    var last by remember { mutableStateOf(Tool.PEN) }
    if (tool.drawsLines && tool != last) SideEffect { last = tool }
    return if (tool.drawsLines) tool else last
}

/**
 * True for a moment after the pen or highlighter is put down. The low-latency surface reports a
 * line up to about half a second after the pen lifts, so it stays that long to hand the line over.
 */
@Composable
private fun lingersAfter(drawing: Boolean): Boolean {
    var lingering by remember { mutableStateOf(false) }
    var hasDrawn by remember { mutableStateOf(false) }
    LaunchedEffect(drawing) {
        if (drawing) {
            hasDrawn = true
        } else if (hasDrawn) {
            lingering = true
            delay(LINGER_MILLIS)
            lingering = false
            hasDrawn = false
        }
    }
    return lingering
}

/**
 * Who takes the pen for the tool in hand: the low-latency surface takes the pen and the
 * highlighter when there is one, and the ordinary way takes everything else.
 */
private class Hands(private val tool: Tool, val wet: WetInk?) {

    /** The tool the ordinary way works with; none while the surface has the pen. */
    val fingerTool: Tool = if (wet == null) tool else Tool.NONE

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
            val line = WetLine(wetArgb(style.argb, paper), style.width, tool == Tool.HIGHLIGHTER, tool == Tool.PEN)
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
    Box(
        Modifier.matchParentSize().pointerInput(tool, where) {
            when (tool) {
                Tool.NONE -> Unit
                Tool.NOTE -> detectTapGestures { finger.pinNote(it, size) }
                else -> trackFinger(
                    onMove = { spot ->
                        live = live + spot
                        onLive(live)
                        if (tool == Tool.ERASER) finger.erase(spot, size)
                    },
                    onLift = {
                        finger.lift(tool, DrawnLine(live), size)
                        live = emptyList()
                        onLive(live)
                    },
                )
            }
        },
    )
}

/** What has been drawn and not yet saved, and the line a finger is drawing the ordinary way. */
private class Dry(val waiting: List<PageAnnotation>, val place: PagePlacement, val live: Pair<List<Offset>, Tool>?)

@Composable
private fun BoxScope.DryInk(dry: Dry, pens: Pens) {
    Canvas(Modifier.matchParentSize()) {
        dry.waiting.forEach { draw(it, dry.place) }
        drawLive(dry.live, pens, dry.place)
    }
}

private val Tool.drawsLines: Boolean get() = this == Tool.PEN || this == Tool.HIGHLIGHTER

/** Turns what a finger does on one page's picture into requests about that page. */
private class FingerOn(
    private val page: PageIndex,
    private val place: PagePlacement,
    private val actions: InkActions,
    val pens: Pens,
) {
    fun pinNote(spot: Offset, picture: IntSize) = actions.askNote(page, place.onPage(spot, picture))

    fun erase(spot: Offset, picture: IntSize) =
        actions.eraseAt(page, place.onPage(spot, picture), place.aspect(picture))

    fun lift(tool: Tool, drawn: DrawnLine, picture: IntSize) {
        val line = LinePoints(page, drawn.spots.map { place.onPage(it, picture) }, drawn.pressures)
        finish(tool, line, Drawing(actions, pens))
    }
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

/** Where a finished line is reported, and the pens it was drawn with. */
private class Drawing(val actions: InkActions, val pens: Pens)

/** A finished line in page terms: where it ran and how hard the pen pressed along it. */
private class LinePoints(val page: PageIndex, val points: List<PagePoint>, val pressures: List<Float>)

/** What lifting the finger does with the line it drew. */
private fun finish(tool: Tool, line: LinePoints, with: Drawing) {
    val points = line.points
    val actions = with.actions
    if (points.size < 2) return
    when (tool) {
        Tool.PEN -> actions.drew(PageAnnotation.Ink(line.page, with.pens.pen(points, line.pressures)))
        Tool.HIGHLIGHTER -> actions.drew(PageAnnotation.Ink(line.page, with.pens.highlighter(points)))
        Tool.TEXT_HIGHLIGHTER -> actions.markText(line.page, points.first(), points.last())
        else -> Unit
    }
}

private const val LINGER_MILLIS = 1_000L
