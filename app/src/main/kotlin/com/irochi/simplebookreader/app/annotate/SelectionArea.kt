package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Loop
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.boxAsDrawn
import kotlin.math.roundToInt

/** What the selection tool works with on one page: the page among those on the screen, what is picked, and the desk. */
internal class SelectionOn(
    val place: PagePlacement,
    /** What is picked, on whatever page it is held. */
    val picked: Selection?,
    val ink: InkLayer,
    val across: Across,
) {
    val page: PageIndex get() = across.seat.page

    /** The reader's own lines picked on this page, which are drawn here while they lie still. */
    val still: List<PageAnnotation> get() = picked?.drawnOn(page).orEmpty()

    /** A path drawn on this page's picture as it runs on every page it may pick on, this page first. */
    fun onEachPage(path: List<Offset>, picture: IntSize): List<Pair<PageIndex, List<PagePoint>>> =
        across.pages.onEachPage(across.seat, path, picture)

    /**
     * What is picked as a finger on this page, whose picture is so large, can take hold of it:
     * all of it at once, on whatever pages it lies, where the pages on the screen hold all of it;
     * else only on the page it was picked on, each line staying on its own page. Null when
     * nothing is picked, or nothing of it can be taken hold of here.
     */
    fun held(picture: IntSize): Held? {
        val picked = picked ?: return null
        val onGround = across.pages.ground(across.seat)?.let { HeldOnGround.of(it, picked) }
        return onGround ?: HeldOnPage.of(across.seat, picked, picture)
    }
}

/**
 * One drag of the selection tool on a page, from touching down to lifting. Begun on a corner of
 * the box around what is picked, it resizes; begun inside the box, it moves; begun anywhere else,
 * it draws a new loop, or with the box setting drags out a rectangle.
 */
internal class SelectionDrag(
    private val on: SelectionOn,
    private val picture: IntSize,
    private val reach: Float,
    start: Offset,
    /** The pen's button was held as it touched: the loop takes away from what is picked, and never moves it. */
    private val takesAway: Boolean = false,
) {
    private val held: Held? = on.held(picture).takeUnless { takesAway }
    private val anchor: Offset? = held?.takeIf { it.resizes }?.let { cornerAcrossFrom(start, it.frame) }
    private val moves = anchor == null && held != null && nearBox(start, held.frame)
    private val boxed = on.ink.state.pens.more.boxSelect

    /** Where the finger has been. */
    var path: List<Offset> = listOf(start)
        private set

    /** True when the drag changes what is picked, and false when it picks anew. */
    val keeps: Boolean get() = anchor != null || moves

    fun to(spot: Offset) {
        path = path + spot
    }

    /** The loop being drawn, to show while it is drawn; empty while what is picked is being changed. */
    val loop: List<Offset>
        get() = when {
            keeps -> emptyList()
            boxed -> rectangle(path.first(), path.last())
            else -> path
        }

    /** What the drag has made of what is picked so far; null while it draws a loop. */
    val live: Reshaped?
        get() = when {
            held == null -> null
            anchor != null -> held.sized(factorFrom(anchor), anchor)
            moves -> held.moved(path.last() - path.first())
            else -> null
        }

    /** The finger lifted: what is picked takes the change, or the loop drawn picks anew. */
    fun finish() {
        val selecting = on.ink.selecting ?: return
        val made = live
        val was = on.picked
        when {
            made != null && was != null -> selecting.becomes(was, made.lines)
            path.size <= 2 -> Unit
            takesAway -> selecting.unpickAcross(drawnLoops())
            else -> selecting.selectAcross(drawnLoops())
        }
    }

    /** The loop drawn, on every page on the screen: carried over the edge, it picks on the page beside too. */
    private fun drawnLoops(): List<Pair<PageIndex, Loop>> = on.onEachPage(path, picture).map { (page, spots) ->
        page to if (boxed) Loop.box(spots.first(), spots.last()) else Loop(spots)
    }

    /** How many times further from the anchor the finger is now than where it took hold. */
    private fun factorFrom(fixed: Offset): Float {
        val before = (path.first() - fixed).getDistance()
        return if (before == 0f) 1f else (path.last() - fixed).getDistance() / before
    }

    /** The corner of the box opposite the one the finger took hold of; null when it took hold of none. */
    private fun cornerAcrossFrom(spot: Offset, around: Rect): Offset? {
        val corners = listOf(
            around.topLeft to around.bottomRight,
            around.topRight to around.bottomLeft,
            around.bottomRight to around.topLeft,
            around.bottomLeft to around.topRight,
        )
        return corners.firstOrNull { (taken, _) -> (taken - spot).getDistance() <= reach }?.second
    }

    /** Inside the box, or close enough to it that a box around one thin line can still be taken hold of. */
    private fun nearBox(spot: Offset, around: Rect): Boolean =
        around.inflate(reach).let { spot.x in it.left..it.right && spot.y in it.top..it.bottom }
}

internal fun rectangle(from: Offset, to: Offset): List<Offset> =
    listOf(from, Offset(to.x, from.y), to, Offset(from.x, to.y), from)

/**
 * Lies over a page while the selection tool is in hand: it takes the finger, shows the loop being
 * drawn, and draws what is picked on this page with the box around all of it. While what is
 * picked is moved or resized, it draws what this page would keep of it if the finger lifted now.
 */
@Composable
internal fun BoxScope.SelectionArea(on: SelectionOn) {
    var loop by remember { mutableStateOf(emptyList<Offset>()) }
    val boxed = on.ink.state.pens.more.boxSelect
    // The reader's choice as it is when the touch lands, not as it was when this page was first touched.
    val now by rememberUpdatedState(on)
    val telling = tellWhereTheBoxIs(on)
    val pages = on.across.pages
    val area = Modifier.matchParentSize().testTag(AnnotateTags.SELECTION_AREA).then(telling)
    Canvas(
        area.pointerInput(on.page, on.picked, boxed) {
            var drag: SelectionDrag? = null
            var takesAway = false
            trackFinger(
                // With only the pen drawing, a finger picks nothing: it is left to turn and enlarge the pages.
                takes = {
                    takesAway = it.type == PointerType.Stylus && currentEvent.buttons.isPrimaryPressed
                    now.ink.works(it.type)
                },
                onMove = { spot ->
                    val going = drag?.also { it.to(spot) }
                        ?: SelectionDrag(on, size, HANDLE_REACH.dp.toPx(), spot, takesAway)
                    drag = going
                    loop = going.loop
                    pages.reshaping = going.live
                    pages.looping = on.across.seat to going.loop
                },
                onEnd = { lifted ->
                    if (lifted) drag?.finish()
                    drag = null
                    loop = emptyList()
                    pages.reshaping = null
                    pages.looping = null
                },
            )
        },
    ) {
        val reshaping = pages.reshaping
        if (reshaping != null) drawReshaped(on, reshaping) else drawStill(on)
        drawLoop(loop)
        drawLoop(pages.loopBeside(on.across.seat))
    }
}

/**
 * Tells whoever places the bar for what is picked where on screen the box around it is: whenever
 * the page is laid out anew, whenever what is picked changes, at every step while it is moved or
 * resized, so that the bar goes along with it and does not jump after it once the finger lifts,
 * and that it is gone when the selection tool is put down. The page what is picked is held on is
 * the one that tells.
 */
@Composable
private fun tellWhereTheBoxIs(on: SelectionOn): Modifier {
    val spot = LocalSelectionSpot.current ?: return Modifier
    var placed by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Read here, so that every step of a drag tells anew.
    val reshaping = on.across.pages.reshaping
    fun tell(page: LayoutCoordinates?) = spot.seen(on.page, page?.let { boxOnScreen(on, it, reshaping) })
    SideEffect { tell(placed) }
    DisposableEffect(on.page) { onDispose { spot.seen(on.page, null) } }
    return Modifier.onGloballyPositioned {
        placed = it
        tell(it)
    }
}

/**
 * The box as it stands on screen, from where the page's picture is laid out: as [reshaping] has
 * made it while what is picked is moved or resized. Null when this page has none to tell.
 */
private fun boxOnScreen(on: SelectionOn, page: LayoutCoordinates, reshaping: Reshaped?): Rect? {
    val tells = page.isAttached && on.picked?.page == on.page
    val box = if (tells) frameNow(on, page, reshaping) else null
    return box?.let { Rect(page.localToRoot(it.topLeft), page.localToRoot(it.bottomRight)) }
}

/** The frame round what is picked, in this page's pixels: as a drag has made it so far, or as it lies still. */
private fun frameNow(on: SelectionOn, page: LayoutCoordinates, reshaping: Reshaped?): Rect? =
    reshaping?.boxSeenFrom(on.across.seat) ?: on.held(page.size)?.frame

/** What this page would keep of what is being moved or resized if the finger lifted now, and the box around it all. */
private fun DrawScope.drawReshaped(on: SelectionOn, made: Reshaped) {
    made.lines.filter { it.page == on.page }.forEach { draw(it, on.place) }
    made.boxSeenFrom(on.across.seat)?.let { drawBox(it, handles = made.resizes) }
}

/**
 * What is picked on this page as it lies still, and the box around all that is picked. The box
 * is one, on whatever pages what is picked lies, and every page draws it: each shows what of it
 * lies over its own picture. Where this page cannot take hold of what is picked, the lines here
 * have a box of their own with no corners.
 */
private fun DrawScope.drawStill(on: SelectionOn) {
    on.still.forEach { draw(it, on.place) }
    val held = on.held(IntSize(size.width.roundToInt(), size.height.roundToInt()))
    val box = held?.frame ?: boxAsDrawn(on.still, on.place.aspect(size))?.let { on.place.onPicture(it, size) }
    box?.let { drawBox(it, handles = held?.resizes == true) }
}

private fun DrawScope.drawBox(around: Rect, handles: Boolean) {
    val dashes = StrokeStyle(BOX_LINE, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH, DASH)))
    drawRect(BOX_BLUE, around.topLeft, around.size, style = dashes)
    // A box with no corners to take hold of is one that cannot be resized.
    rectangle(around.topLeft, around.bottomRight).take(if (handles) CORNERS else 0).forEach { corner ->
        drawCircle(Color.White, HANDLE, corner)
        drawCircle(BOX_BLUE, HANDLE, corner, style = StrokeStyle(BOX_LINE))
    }
}

private fun DrawScope.drawLoop(loop: List<Offset>) {
    if (loop.size < 2) return
    val path = Path().apply {
        moveTo(loop.first().x, loop.first().y)
        loop.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val dashes = StrokeStyle(BOX_LINE, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH, DASH)))
    drawPath(path, BOX_BLUE, style = dashes)
}

private const val HANDLE_REACH = 22
private const val HANDLE = 9f
private const val BOX_LINE = 3f
private const val DASH = 12f
private const val CORNERS = 4
private const val BOX_BLUE_ARGB = 0xFF1976D2
private val BOX_BLUE = Color(BOX_BLUE_ARGB)
