package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

/**
 * The line of a pen that is beginning to annotate: the one followed [here], on the page's own
 * layer, or the one [elsewhere] follows, which this page keeps once the pen has lifted.
 */
@Composable
internal fun BoxScope.Begun(here: List<Offset>, elsewhere: BegunElsewhere?, beginning: Beginning, where: Seen) {
    BegunLine(elsewhere.orHere(here), beginning, where.place)
    if (elsewhere != null) KeptOnceLifted(elsewhere, beginning, where.picture)
}

/** The line of a pen that is beginning to annotate, drawn the ordinary way while it is drawn. */
@Composable
private fun BoxScope.BegunLine(line: List<Offset>, beginning: Beginning, place: PagePlacement) {
    val live = beginning.live(line, LocalPaper.current)
    Canvas(Modifier.matchParentSize()) { drawLive(live, beginning::linesOf, place) }
}

/** The page keeps the line a pen began elsewhere, once the pen has lifted from it. */
@Composable
private fun KeptOnceLifted(elsewhere: BegunElsewhere, beginning: Beginning, picture: IntSize) {
    LaunchedEffect(elsewhere.lifted, picture) { elsewhere.keptBy(beginning, picture) }
}

/** The line followed [here], or while there is none, the one followed elsewhere. */
private fun BegunElsewhere?.orHere(here: List<Offset>): List<Offset> = here.ifEmpty { this?.line.orEmpty() }

/** How a page is seen on screen: the part of it shown, and how large its picture is. */
internal class Seen(val place: PagePlacement, val picture: IntSize)

/**
 * The line of a pen that began annotating by touching pages that take their touches as a view of
 * their own, as an EPUB's do while they are read: whoever follows the pen there says here where
 * it goes, and the page that comes to be drawn on shows the line and keeps it.
 */
@Stable
class BegunElsewhere {
    /** The line so far, in the pixels of the page's picture; empty while none is drawn. */
    var line: List<Offset> by mutableStateOf(emptyList())
        private set

    /** The line the pen has lifted from, until a page has kept it. */
    var lifted: DrawnLine? by mutableStateOf(null)
        private set

    fun cameTo(spot: Offset) {
        line += spot
    }

    /** The pen is done: it [lifted] and its line is to be kept, or it was called off and the line goes. */
    fun ended(lifted: Boolean) {
        if (lifted && line.size > 1) this.lifted = DrawnLine(line) else line = emptyList()
    }

    /** The page whose picture is [picture] large keeps the line the pen lifted from, once it has a size. */
    internal fun keptBy(beginning: Beginning, picture: IntSize) {
        val drawn = lifted?.takeIf { picture.width > 0 && picture.height > 0 } ?: return
        beginning.keep(drawn, picture)
        lifted = null
        line = emptyList()
    }
}
