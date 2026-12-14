package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.reading.Paper

/**
 * A pen that touches a page being read begins annotating, if the reader wants that, and draws its
 * line. The surface that draws under the pen is not there yet when it lands, so this first line is
 * followed here and drawn the ordinary way; the pen's next line finds the surface in place.
 */
internal class Beginning(private val finger: FingerOn, private val ink: InkLayer) {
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

    /** The line as it is drawn while the pen draws it: with the tool it will be kept with, if that tool draws lines. */
    fun live(line: List<Offset>, paper: Paper): LiveLine? = LiveLine(line, tool, paper).takeIf { tool.drawsLines }

    /** What the tool leaves on this page of a line drawn so far. */
    fun linesOf(tool: Tool, drawn: DrawnLine, picture: IntSize) = finger.linesOf(tool, drawn, picture)

    fun begin() {
        ink.pen.onBegin?.invoke()
    }

    /** The line has come through [spots] so far, or with none has come to nothing: the pages beside show it. */
    fun grows(spots: List<Offset>) = finger.across.grows(tool, spots)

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
internal fun Modifier.penBegins(where: Any, beginning: Beginning, line: MutableState<List<Offset>>): Modifier {
    val now by rememberUpdatedState(beginning)
    return pointerInput(where) {
        trackFinger(
            takes = { now.takes(it, currentEvent.buttons.isPrimaryPressed, size) },
            onMove = { spot ->
                if (line.value.isEmpty()) now.begin()
                line.value += spot
                now.grows(line.value)
            },
            onEnd = { lifted ->
                if (lifted) now.keep(DrawnLine(line.value), size) else now.grows(emptyList())
                line.value = emptyList()
            },
        )
    }
}

/** The line of a pen that is beginning to annotate, drawn the ordinary way while it is drawn. */
@Composable
internal fun BoxScope.BegunLine(line: List<Offset>, beginning: Beginning, place: PagePlacement) {
    val live = beginning.live(line, LocalPaper.current)
    Canvas(Modifier.matchParentSize()) { drawLive(live, beginning::linesOf, place) }
}
