package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Loop
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageBox
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.boxAround
import com.irochi.simplebookreader.domain.annotation.moved
import com.irochi.simplebookreader.domain.annotation.scaled

/** What the selection tool works with on one page: the page, what is picked on it, and the desk. */
internal class SelectionOn(
    val page: PageIndex,
    val place: PagePlacement,
    val picked: Selection?,
    val ink: InkLayer,
    /** The stretches on this page of strokes picked on another: they are drawn here and follow what is picked. */
    val beside: List<PageAnnotation> = emptyList(),
    /** This page among those on the screen; without it the loop picks on this page alone. */
    val across: Across? = null,
) {
    /** A path drawn on this page's picture as it runs on every page it may pick on, this page first. */
    fun onEachPage(path: List<Offset>, picture: IntSize): List<Pair<PageIndex, List<PagePoint>>> =
        across?.pages?.onEachPage(across.seat, path, picture) ?: listOf(page to path.map { place.onPage(it, picture) })
}

/** How what is picked is being changed while the finger is still down. */
internal sealed interface Live {
    /** Moved by so much of the page. */
    class Moved(val by: Shift) : Live

    /** Made [factor] times as large, the corner at [anchor] staying where it is. */
    class Sized(val factor: Float, val anchor: PagePoint) : Live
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
) {
    private val box: PageBox? = on.picked?.box
    private val corner: PagePoint? = on.picked?.boxToResize?.let { cornerAcrossFrom(start, it) }
    private val moves = corner == null && box != null && nearBox(start, box)
    private val boxed = on.ink.state.pens.more.boxSelect

    /** Where the finger has been. */
    var path: List<Offset> = listOf(start)
        private set

    /** True when the drag changes what is picked, and false when it picks anew. */
    val keeps: Boolean get() = corner != null || moves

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

    /** The change in progress, kept within the page, to show while the finger is down. */
    val live: Live?
        get() {
            val around = box
            val anchor = corner
            return when {
                around == null -> null
                anchor != null -> Live.Sized(around.scaleWithin(anchor, factorFrom(anchor)), anchor)
                moves -> on.place.moveOnPage(path.last() - path.first(), picture)
                    .let { Live.Moved(on.picked?.shiftWithin(it.dx, it.dy) ?: around.shiftWithin(it.dx, it.dy)) }
                else -> null
            }
        }

    /** The finger lifted: what is picked takes the change, or the loop drawn picks anew. */
    fun finish() {
        val selecting = on.ink.selecting ?: return
        when (val change = live) {
            is Live.Moved -> selecting.change { it.moved(change.by) }
            is Live.Sized -> selecting.change { it.scaled(change.factor, change.anchor) }
            null -> if (path.size > 2) selecting.selectAcross(drawnLoops())
        }
    }

    /** The loop drawn, on every page on the screen: carried over the edge, it picks on the page beside too. */
    private fun drawnLoops(): List<Pair<PageIndex, Loop>> = on.onEachPage(path, picture).map { (page, spots) ->
        page to if (boxed) Loop.box(spots.first(), spots.last()) else Loop(spots)
    }

    /** How many times further from the anchor the finger is now than where it took hold. */
    private fun factorFrom(anchor: PagePoint): Float {
        val fixed = on.place.onPicture(anchor, picture.toSize())
        val before = (path.first() - fixed).getDistance()
        return if (before == 0f) 1f else (path.last() - fixed).getDistance() / before
    }

    /** The corner of the box opposite the one the finger took hold of; null when it took hold of none. */
    private fun cornerAcrossFrom(spot: Offset, around: PageBox): PagePoint? {
        val corners = listOf(
            PagePoint(around.left, around.top) to PagePoint(around.right, around.bottom),
            PagePoint(around.right, around.top) to PagePoint(around.left, around.bottom),
            PagePoint(around.right, around.bottom) to PagePoint(around.left, around.top),
            PagePoint(around.left, around.bottom) to PagePoint(around.right, around.top),
        )
        fun near(held: PagePoint) = (on.place.onPicture(held, picture.toSize()) - spot).getDistance() <= reach
        return corners.firstOrNull { (held, _) -> near(held) }?.second
    }

    /** Inside the box, or close enough to it that a box around one thin line can still be taken hold of. */
    private fun nearBox(spot: Offset, around: PageBox): Boolean {
        val from = on.place.onPicture(PagePoint(around.left, around.top), picture.toSize())
        val to = on.place.onPicture(PagePoint(around.right, around.bottom), picture.toSize())
        return spot.x in (from.x - reach)..(to.x + reach) && spot.y in (from.y - reach)..(to.y + reach)
    }
}

private fun IntSize.toSize() = Size(width.toFloat(), height.toFloat())

internal fun rectangle(from: Offset, to: Offset): List<Offset> =
    listOf(from, Offset(to.x, from.y), to, Offset(from.x, to.y), from)

/**
 * Lies over a page while the selection tool is in hand: it takes the finger, shows the loop being
 * drawn, and draws what is picked with a box around it, following the finger as it is moved or resized.
 */
@Composable
internal fun BoxScope.SelectionArea(on: SelectionOn) {
    var loop by remember { mutableStateOf(emptyList<Offset>()) }
    var live by remember { mutableStateOf<Live?>(null) }
    val boxed = on.ink.state.pens.more.boxSelect
    val telling = tellWhereTheBoxIs(on)
    val pages = LocalPagesOnScreen.current
    val area = Modifier.matchParentSize().testTag(AnnotateTags.SELECTION_AREA).then(telling)
    Canvas(
        area.pointerInput(on.page, on.picked, boxed) {
            var drag: SelectionDrag? = null
            trackFinger(
                onMove = { spot ->
                    val going = drag?.also { it.to(spot) } ?: SelectionDrag(on, size, HANDLE_REACH.dp.toPx(), spot)
                    drag = going
                    loop = going.loop
                    live = going.live
                    pages.moving = (going.live as? Live.Moved)?.by
                    pages.looping = on.across?.seat?.let { it to going.loop }
                },
                onEnd = { lifted ->
                    if (lifted) drag?.finish()
                    drag = null
                    loop = emptyList()
                    live = null
                    pages.moving = null
                    pages.looping = null
                },
            )
        },
    ) {
        drawPicked(on, live)
        drawBeside(on, pages.moving)
        drawLoop(loop)
        drawLoop(on.across?.let { pages.loopBeside(it.seat) }.orEmpty())
    }
}

/**
 * Tells whoever places the bar for what is picked where on screen the box around it is: whenever
 * the page is laid out anew, whenever what is picked changes, and that it is gone when the
 * selection tool is put down.
 */
@Composable
private fun tellWhereTheBoxIs(on: SelectionOn): Modifier {
    val spot = LocalSelectionSpot.current ?: return Modifier
    var placed by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val around = on.picked?.box
    fun tell(page: LayoutCoordinates?) = spot.seen(on.page, page?.let { boxOnScreen(around, on.place, it) })
    SideEffect { tell(placed) }
    DisposableEffect(on.page) { onDispose { spot.seen(on.page, null) } }
    return Modifier.onGloballyPositioned {
        placed = it
        tell(it)
    }
}

/** The box as it stands on screen, from where the page's picture is laid out; null when there is no box. */
private fun boxOnScreen(around: PageBox?, place: PagePlacement, page: LayoutCoordinates): Rect? {
    if (around == null || !page.isAttached) return null
    val picture = page.size.toSize()
    val from = page.localToRoot(place.onPicture(PagePoint(around.left, around.top), picture))
    val to = page.localToRoot(place.onPicture(PagePoint(around.right, around.bottom), picture))
    return Rect(from, to)
}

/** What is picked and the box around it, moved or resized as [live] says. */
private fun DrawScope.drawPicked(on: SelectionOn, live: Live?) {
    val picked = on.picked ?: return
    val body: DrawScope.() -> Unit = { drawBoxed(picked, on.place, following = live != null) }
    when (live) {
        is Live.Moved -> on.place.moveOnPicture(live.by, size).let { translate(it.x, it.y, body) }
        is Live.Sized -> scale(live.factor, on.place.onPicture(live.anchor, size), body)
        null -> body()
    }
}

/** The stretches on this page of strokes picked on another, moved as far as what is picked is being moved. */
private fun DrawScope.drawBeside(on: SelectionOn, moving: Shift?) {
    if (on.beside.isEmpty()) return
    val by = on.place.moveOnPicture(moving ?: Shift(0f, 0f), size)
    translate(by.x, by.y) {
        on.beside.forEach { draw(it, on.place) }
        boxAround(on.beside)?.let { drawBox(it, on.place, handles = false) }
    }
}

/**
 * The lines picked and the box around them. The file's own lines are part of the page's picture,
 * so they are drawn here only while they are [following] the finger.
 */
private fun DrawScope.drawBoxed(picked: Selection, place: PagePlacement, following: Boolean) {
    picked.drawn.forEach { draw(it, place) }
    if (following) picked.inFile.forEach { draw(it.annotation, place) }
    picked.box?.let { drawBox(it, place, handles = picked.resizes) }
}

private fun DrawScope.drawBox(around: PageBox, place: PagePlacement, handles: Boolean) {
    val from = place.onPicture(PagePoint(around.left, around.top), size)
    val to = place.onPicture(PagePoint(around.right, around.bottom), size)
    val dashes = StrokeStyle(BOX_LINE, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH, DASH)))
    drawRect(BOX_BLUE, from, Size(to.x - from.x, to.y - from.y), style = dashes)
    // A box with no corners to take hold of is one that cannot be resized.
    rectangle(from, to).take(if (handles) CORNERS else 0).forEach { corner ->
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
