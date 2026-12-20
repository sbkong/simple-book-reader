package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.annotate.ModeIcon
import com.irochi.simplebookreader.app.reader.HandBesideThePen
import com.irochi.simplebookreader.app.reader.Lifted
import com.irochi.simplebookreader.app.reader.PenOnPage
import com.irochi.simplebookreader.app.reader.ReaderGestureHandler
import com.irochi.simplebookreader.app.reader.Touch
import com.irochi.simplebookreader.app.reader.taken
import com.irochi.simplebookreader.domain.annotation.DrawnOnScreen
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.delay

/** What drawing on the pages does: a finished line is kept, the eraser rubs a spot, and the pages are turned. */
internal class InkHand(
    val onLine: (DrawnOnScreen) -> Unit,
    val onRub: (x: Float, y: Float, reach: Float) -> Unit,
    val onTurn: (Side) -> Unit,
)

/**
 * Lies over the pages while the reader draws on them and takes every touch: a pen or finger draws
 * a line with the pen or highlighter, or rubs lines out with the eraser. With "pen only" chosen a
 * finger draws nothing and reads on instead, turning the pages as it does while reading. The line
 * is shown under the pen until the page has drawn it itself.
 */
@Composable
internal fun BoxScope.InkOverlay(state: InkState, hand: InkHand) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var live by remember { mutableStateOf(emptyList<Offset>()) }
    val look = state.lineOn(pageWidthOf(size))
    val drawing by rememberUpdatedState(Drawing(look, state.pens.penOnly, hand))
    // A finished line stays a moment, until the page shows it; a line that could not be kept goes too.
    LaunchedEffect(live, state.lines) {
        delay(LINGER_MILLIS)
        live = emptyList()
    }
    val area = Modifier
        .matchParentSize()
        .testTag(EpubTags.INK_AREA)
        .onSizeChanged { size = it }
        .pointerInput(Unit) {
            val hands = Hands({ drawing }, HandBesideThePen())
            awaitEachGesture { live = follow(hands) { live = it } }
        }
    Canvas(area) { if (look != null) drawLine(live, look) }
}

/** What a touch on the overlay does just now, and what tells the hand resting by the pen from a finger that reads. */
private class Hands(val drawing: () -> Drawing, val beside: HandBesideThePen)

/**
 * Follows one touch from the moment it lands until every finger is up, telling [onLine] the line
 * so far as it grows, and gives back the line as it ended.
 */
private suspend fun AwaitPointerEventScope.follow(hands: Hands, onLine: (List<Offset>) -> Unit): List<Offset> {
    val drawing = hands.drawing
    val down = awaitFirstDown()
    val spots = mutableListOf(down.position)
    if (!drawing().takes(down)) return readOn(down, hands)
    // The pen has only touched so far: that is already a dot, or a spot rubbed.
    onLine(drawing().along(spots.toList()))
    do {
        val event = awaitPointerEvent()
        val moved = event.changes.first()
        moved.consume()
        hands.beside.seen(moved.type)
        if (moved.pressed) spots += moved.position
        onLine(drawing().along(spots.toList()))
    } while (event.changes.any { it.pressed })
    drawing().finished(spots)
    return drawing().along(spots.toList())
}

/**
 * A finger that draws nothing, because only the pen does, reads on as it does on a page being
 * read while the pen writes: a quick swipe or a quick tap at a side turns the pages. The hand
 * resting beside the pen turns nothing: that is a finger come down while the pen was just here,
 * or one that stays. Every such touch is taken, so that none reaches the pages under the area.
 */
private suspend fun AwaitPointerEventScope.readOn(down: PointerInputChange, hands: Hands): List<Offset> {
    val rests = hands.beside.keepsOff(down.type, PenOnPage.WRITES)
    val touch = Touch(viewConfiguration.touchSlop)
    do {
        val event = awaitPointerEvent()
        hands.beside.seen(event.changes.first().type)
        val _ = touch.follow(event)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
    val lasted = currentEvent.changes.first().uptimeMillis - down.uptimeMillis
    val taken = rests || taken(down, lasted, PenOnPage.WRITES)
    touch.report(Lifted(down.position, size, swipesTurnPages = true, taken), Turns { hands.drawing().turn(it) })
    return emptyList()
}

/** Of everything a finger can ask of pages, an EPUB being drawn on answers one thing: a turn. */
private class Turns(private val onTurn: (Side) -> Unit) : ReaderGestureHandler {
    override fun transform(pinch: Pinch) = Unit

    override fun turnToward(side: Side) = onTurn(side)

    override fun pageIsWiderThanScreen() = false
}

/** The line under the pen: through its spots, or a dot where there is only one. */
private fun DrawScope.drawLine(spots: List<Offset>, look: LineLook) {
    val first = spots.firstOrNull() ?: return
    val path = Path().apply {
        moveTo(first.x, first.y)
        spots.drop(1).forEach { lineTo(it.x, it.y) }
        if (spots.size == 1) lineTo(first.x + DOT, first.y)
    }
    val strength = if (look.seeThrough) MARKER_STRENGTH else 1f
    val ink = Color(look.argb).let { it.copy(alpha = it.alpha * strength) }
    drawPath(path, ink, style = Stroke(look.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** What a touch on the overlay does with the tool in hand. */
private class Drawing(private val look: LineLook?, private val penOnly: Boolean, private val hand: InkHand) {
    /** A finger draws only when a pen is not asked for. */
    fun takes(down: PointerInputChange): Boolean = !penOnly || down.type == PointerType.Stylus

    /** A finger that reads turned the pages toward [side]. */
    fun turn(side: Side) = hand.onTurn(side)

    /** The line to show under the pen so far; the eraser shows none and rubs where it is. */
    fun along(spots: List<Offset>): List<Offset> {
        if (look != null) return spots
        spots.last().let { hand.onRub(it.x, it.y, ERASER_REACH) }
        return emptyList()
    }

    fun finished(spots: List<Offset>) {
        val drawn = look ?: return
        hand.onLine(DrawnOnScreen(spots.map { it.x to it.y }, InkColor(drawn.argb), drawn.width, drawn.seeThrough))
    }
}

/** A page is as wide as the pages' area, or half of it where two columns stand side by side. */
internal fun pageWidthOf(area: IntSize): Float =
    if (area.width > area.height) area.width / 2f else area.width.toFloat()

private const val LINGER_MILLIS = 700L
private const val DOT = 0.5f
private const val MARKER_STRENGTH = 0.5f
private const val ERASER_REACH = 24f

/** Drawing by hand on the pages of the book on screen: how it stands, and what does it. Not offered without [ink]. */
internal class Inking(val state: InkState, val ink: EpubInkViewModel?, val session: EpubSession?) {
    /** Whether the reader is drawing just now. */
    val drawing: Boolean get() = state.on && ready != null

    /** The view model and the open book, once there are both. */
    val ready: Pair<EpubInkViewModel, EpubSession>? get() = if (ink != null && session != null) ink to session else null
}

@Composable
internal fun inkingOn(session: EpubSession?, ink: EpubInkViewModel?): Inking {
    val state = ink?.state?.collectAsStateWithLifecycle()?.value ?: InkState()
    return Inking(state, ink, session)
}

/** Begins drawing on the pages, or ends it. */
@Composable
internal fun InkButton(inking: Inking) {
    val (ink, _) = inking.ready ?: return
    val toggle: () -> Unit = { if (inking.state.on) ink.finish() else ink.start() }
    IconButton(onClick = toggle, modifier = Modifier.testTag(EpubTags.INK)) {
        ModeIcon(inking.state.on)
    }
}

/** Keeps the lines drawn in the pages in step with the ones kept. */
@Composable
internal fun DrawnInk(inking: Inking) {
    val (_, session) = inking.ready ?: return
    LaunchedEffect(session, inking.state.lines) { session.ink.show(inking.state.lines) }
}

/**
 * The area the reader draws on and the tools to draw with, over the pages, while they are drawing.
 * [onTurned] hears of each turn of the pages made from here, as soon as it is made.
 */
@Composable
internal fun BoxScope.InkOnPages(inking: Inking, onTurned: () -> Unit = {}) {
    val (ink, session) = inking.ready?.takeIf { inking.state.on } ?: return
    val hand = InkHand(
        onLine = { ink.drew(it, session.ink) },
        onRub = { x, y, reach -> ink.rubbed(x, y, reach, session.ink) },
        onTurn = { side -> if (session.turn(side)) onTurned() },
    )
    InkOverlay(inking.state, hand)
    InkBar(inking.state, ink, hand)
}
