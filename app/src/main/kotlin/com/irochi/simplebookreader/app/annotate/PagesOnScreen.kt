package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlin.math.roundToInt

/**
 * A page on the screen that lines can be drawn on: where its picture lies, once it has been laid
 * out, and what a line drawn across that picture leaves on the page.
 */
internal class PageOnScreen(val page: PageIndex) {
    var where: LayoutCoordinates? = null

    /** Where the picture lies now, while it is on the screen. */
    val placed: LayoutCoordinates? get() = where?.takeIf { it.isAttached }

    /** How the page lies in its picture: which part of it the picture shows. */
    var place: PagePlacement = PagePlacement(ContentBounds.WHOLE_PAGE)

    /**
     * Where a spot lies on this page, when it lies on its picture at all: the spot is given in
     * the pixels of the page laid out at [from].
     */
    fun spotFrom(from: LayoutCoordinates, spot: Offset): SpotOnPage? {
        val here = placed ?: return null
        val mine = here.localPositionOf(from, spot)
        val inside = mine.x in 0f..here.size.width.toFloat() && mine.y in 0f..here.size.height.toFloat()
        return if (inside) SpotOnPage(page, place.onPage(mine, here.size), place.aspect(here.size)) else null
    }

    /** This page's place on the ground that is the pixels of the page laid out at [from]; null while it has none. */
    fun lotSeenFrom(from: LayoutCoordinates): Lot? {
        val here = placed?.takeIf { it.size.width > 0 && it.size.height > 0 } ?: return null
        val corner = from.localPositionOf(here, Offset.Zero)
        val far = from.localPositionOf(here, Offset(here.size.width.toFloat(), here.size.height.toFloat()))
        val scale = Offset((far.x - corner.x) / here.size.width, (far.y - corner.y) / here.size.height)
        return Lot(this, here.size, corner, scale)
    }

    /** The lines [tool] leaves on this page of a line given in this page's own pixels, in a picture so large. */
    var linesOf: (Tool, DrawnLine, IntSize) -> List<PageAnnotation> = { _, _, _ -> emptyList() }
}

/** A spot on a page: the page, the spot in the page's own terms, and the page's width over its height. */
internal class SpotOnPage(val page: PageIndex, val at: PagePoint, val aspect: Float)

/**
 * The pages now on the screen. A line begun on one of them and carried over others is kept on
 * each page it crossed, as that page's own line: with two pages side by side a line can be drawn
 * from one onto the other.
 */
internal class PagesOnScreen {
    private val pages = mutableMapOf<PageIndex, PageOnScreen>()

    /** How wide and how tall a whole page is on the screen just now, in pixels; null while none is laid out. */
    val pageSize: Size?
        get() = pages.values.firstNotNullOfOrNull { seat ->
            seat.placed?.size?.takeIf { it.width > 0 && it.height > 0 }?.let { picture ->
                val wide = seat.place.pageWidth(picture)
                Size(wide, wide / seat.place.aspect(picture))
            }
        }

    /** The line being drawn just now, if one is: every page it runs over shows its share of it at once. */
    var growing: GrowingLine? by mutableStateOf(null)

    /**
     * The line being drawn on another page, as it runs in the pixels of [page]; nothing while no
     * line is being drawn, or the one that is began on [page] itself, which shows it its own way.
     */
    fun growingBeside(page: PageOnScreen): Pair<DrawnLine, Tool>? {
        val line = growing ?: return null
        return if (line.from === page) null else line.seenFrom(page)
    }

    /**
     * What a drag is making of what is picked just now, while the finger is still down: every
     * page shows what it would keep of it if the finger lifted.
     */
    var reshaping: Reshaped? by mutableStateOf(null)

    /** The pages on the screen as they lie around [seat], in its pixels; null until it has been laid out. */
    fun ground(seat: PageOnScreen): Ground? {
        val from = seat.placed ?: return null
        return Ground(seat, pages.values.sortedBy { it.page.value }.mapNotNull { it.lotSeenFrom(from) })
    }

    /** The loop the selection tool is drawing just now, in the pixels of the page it began on. */
    var looping: Pair<PageOnScreen, List<Offset>>? by mutableStateOf(null)

    /** The loop being drawn on another page, as it runs in the pixels of [page]; nothing while none is. */
    fun loopBeside(page: PageOnScreen): List<Offset> {
        val (begun, spots) = looping ?: return emptyList()
        val from = begun.placed
        val here = page.placed
        val seen = from != null && here != null && begun !== page
        return if (seen) spots.map { here.localPositionOf(from, it) } else emptyList()
    }

    /**
     * The page a spot lies on once it has left the page a touch began on: an eraser or a loop
     * carried from one page onto the one beside works there as it did here. Null while the spot
     * is still on [begun], or on no page at all.
     */
    fun beside(begun: PageOnScreen, spot: Offset): SpotOnPage? {
        val from = begun.placed ?: return null
        val found = pages.values.mapNotNull { it.spotFrom(from, spot) }
        val stillHere = found.any { it.page == begun.page }
        return if (stillHere) null else found.firstOrNull()
    }

    /**
     * A path drawn in the pixels of [begun], whose picture is so large, as it runs on every page
     * on the screen, in each page's own terms: the page it began on first.
     */
    fun onEachPage(begun: PageOnScreen, spots: List<Offset>, picture: IntSize): List<Pair<PageIndex, List<PagePoint>>> {
        val here = begun.page to spots.map { begun.place.onPage(it, picture) }
        val from = begun.placed ?: return listOf(here)
        val others = pages.values.filter { it !== begun }.sortedBy { it.page.value }.mapNotNull { other ->
            other.placed?.let { there ->
                other.page to spots.map { other.place.onPage(there.localPositionOf(from, it), there.size) }
            }
        }
        return listOf(here) + others
    }

    fun put(page: PageOnScreen) {
        pages[page.page] = page
    }

    /** Takes [page] off, unless another has taken its place already. */
    fun remove(page: PageOnScreen) {
        if (pages[page.page] === page) pages -= page.page
        // A line that was being drawn on a page that has gone is not being drawn any more.
        if (growing?.from === page) growing = null
    }

    /**
     * What a line drawn with [tool], given in the pixels of the page it began on, leaves on every
     * page on the screen: the pages in their order in the book, and on each the stretches of the
     * line that lie on it.
     */
    fun linesAcross(begun: PageOnScreen, tool: Tool, drawn: DrawnLine): List<PageAnnotation> {
        val from = begun.where?.takeIf { it.isAttached } ?: return emptyList()
        return pages.values.sortedBy { it.page.value }.flatMap { other ->
            val there = other.where?.takeIf { it.isAttached }
            if (there == null) {
                emptyList()
            } else {
                val seenFromThere = DrawnLine(drawn.spots.map { there.localPositionOf(from, it) }, drawn.pressures)
                other.linesOf(tool, seenFromThere, there.size)
            }
        }
    }
}

/**
 * A line on its way: the page it began on, the tool that draws it, where it has run in that page's
 * pixels, and how hard the pen pressed there if it told.
 */
internal class GrowingLine(
    val from: PageOnScreen,
    val tool: Tool,
    val spots: List<Offset>,
    private val pressures: List<Float> = emptyList(),
) {
    /** The line as it runs in the pixels of [page], once both pages have been laid out. */
    fun seenFrom(page: PageOnScreen): Pair<DrawnLine, Tool>? {
        val from = from.placed
        val here = page.placed
        if (from == null || here == null) return null
        return DrawnLine(spots.map { here.localPositionOf(from, it) }, pressures, lifted = false) to tool
    }
}

/**
 * What a line being drawn on another page shows of itself on this one, while it is being drawn:
 * the very lines this page would keep of it if the pen lifted now, so it is as thick here, and
 * swells with the pen's pressure here, as on the page it began on.
 */
@Composable
internal fun BoxScope.LineFromBeside(across: Across, place: PagePlacement) {
    val paper = LocalPaper.current
    Canvas(Modifier.matchParentSize()) {
        val (line, tool) = across.pages.growingBeside(across.seat) ?: return@Canvas
        val picture = IntSize(size.width.roundToInt(), size.height.roundToInt())
        // As it will be kept on this page, and on this paper.
        val here = asMarkedOn(paper, across.seat.linesOf(tool, line, picture))
        clipRect { here.forEach { draw(it, place) } }
    }
}

internal val LocalPagesOnScreen = staticCompositionLocalOf { PagesOnScreen() }
