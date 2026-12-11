package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.irochi.simplebookreader.app.common.glideTurn
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.PagesTurned
import com.irochi.simplebookreader.domain.reading.Sheet
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.TurnLook
import com.irochi.simplebookreader.domain.reading.Turning
import com.irochi.simplebookreader.domain.reading.anchorToward
import com.irochi.simplebookreader.domain.reading.lookOf
import com.irochi.simplebookreader.domain.reading.visiblePages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * How far the pages of a book are turned at this moment. The pages on screen are laid out from
 * [base]; a finger pulls them part of the way toward what lies beside them, and when the page
 * being read changes they turn the rest of the way and [base] follows.
 *
 * A reader may turn faster than pages do. The pages asked for wait in a row and are turned to one
 * after another, each the quicker the more are waiting, so that no turn is left out.
 */
@Stable
internal class PageTurn(first: PageIndex, private val scope: CoroutineScope) {
    var base by mutableStateOf(first)
        private set

    /** Toward the right above 0, toward the left below it; at 1 or -1 the turn is done. */
    var turned by mutableFloatStateOf(0f)
        private set

    /** The page the turn under way goes to; null while the pages lie still or follow a finger. */
    var heading by mutableStateOf<PageIndex?>(null)
        private set

    /** The pages still to be turned to, the next one first. */
    private val route = ArrayDeque<PageIndex>()
    private var sideOf: (PageIndex, PageIndex) -> Side? = { _, _ -> null }
    private var settling: Job? = null
    private var walking: Job? = null

    /**
     * A finger has pulled the pages this share of the way; they go only toward [sides], where more
     * pages lie. Pages still turning are at once where they were going, and follow the finger from there.
     */
    fun pull(share: Float, sides: Set<Side>) {
        if (route.isNotEmpty() && share == 0f) return
        settling?.cancel()
        walking?.cancel()
        route.lastOrNull()?.let(::landOn)
        turned = share.coerceIn(if (Side.LEFT in sides) -1f else 0f, if (Side.RIGHT in sides) 1f else 0f)
    }

    /** The finger let go without turning the page: the pages fall back. */
    fun letGo() {
        if (turned != 0f && route.isEmpty()) fallBack()
    }

    /**
     * The page being read is now [page]. When that is one turn from where the pages are, as
     * [side] tells for two pages, they turn the rest of the way there; after a jump, or without an
     * effect, they are simply there. Asked back to where they lie, pages part-way over fall back.
     */
    fun goTo(page: PageIndex, side: (from: PageIndex, to: PageIndex) -> Side?) {
        sideOf = side
        val known = route.indexOf(page)
        when {
            page == base -> fallBack()
            known >= 0 -> repeat(route.size - known - 1) { route.removeLast() }
            else -> route.addLast(page)
        }
        if (route.isNotEmpty() && walking?.isActive != true) {
            settling?.cancel()
            walking = scope.launch { walk() }
        }
    }

    private fun fallBack() {
        settling?.cancel()
        walking?.cancel()
        route.clear()
        heading = null
        settling = scope.launch { glideTo(0f) }
    }

    /** Turns to every page waiting, one after another. */
    private suspend fun walk() {
        while (route.isNotEmpty()) {
            // Too far behind to show every turn: the pages in between are passed over.
            while (route.size > MOST_WAITING) landOn(route.first())
            val next = route.first()
            heading = next
            sideOf(base, next)?.let { glideTo(if (it == Side.RIGHT) 1f else -1f) }
            landOn(next)
        }
    }

    /** The pages are at [page], and nothing up to it is waiting any more. */
    private fun landOn(page: PageIndex) {
        repeat(route.indexOf(page) + 1) { route.removeFirst() }
        Snapshot.withMutableSnapshot {
            base = page
            turned = 0f
            if (route.isEmpty()) heading = null
        }
    }

    private suspend fun glideTo(end: Float) = glideTurn(turned, end, waiting = { route.size - 1 }) { turned = it }

    private companion object {
        /** More turns than this waiting, and the earliest are no longer shown. */
        const val MOST_WAITING = 3
    }
}

/**
 * One of the views a turn goes between: its pages from left to right, and the side of the view
 * being read that it lies on. That view itself lies on no side. A view [beyond] is neither: it
 * lies past where a turn under way is going, and is only kept ready.
 */
internal class TurnView(
    val anchor: PageIndex,
    val pages: List<PageIndex>,
    val side: Side?,
    val beyond: Boolean = false,
)

/**
 * The view [turn] lies at and, when pages turn with an effect, the views one turn to either side
 * of it. While a turn is under way the views beside where it is going are made ready as well, for
 * a reader who turns on before it is done.
 */
internal fun viewsAround(turn: PageTurn, reading: ReaderState.Reading, effect: TurnEffect): List<TurnView> {
    val count = reading.book.pageCount
    val layout = reading.layout
    val sides = Side.entries.filter { effect != TurnEffect.NONE }
    fun view(anchor: PageIndex, side: Side?, beyond: Boolean = false) =
        TurnView(anchor, layout.direction.leftToRight(visiblePages(anchor, count, layout.mode)), side, beyond)
    fun beside(page: PageIndex) =
        sides.mapNotNull { side -> anchorToward(side, page, count, layout)?.let { it to side } }
    val around = beside(turn.base).map { (anchor, side) -> view(anchor, side) } + view(turn.base, null)
    val beyond = turn.heading?.let(::beside).orEmpty().map { (anchor, _) -> view(anchor, null, beyond = true) }
    return around + beyond.filter { further -> around.none { it.pages == further.pages } }
}

/** The views on screen and how each of their pages looks while [turn] is where it is. */
internal class TurnScene(
    val turn: PageTurn,
    val views: List<TurnView>,
    private val effect: TurnEffect,
    private val forward: Side,
) {
    val base: TurnView = views.first { it.side == null && !it.beyond }

    /** The sides more pages lie on. */
    val sides: Set<Side> = views.mapNotNull { it.side }.toSet()

    /** The view being turned to and how everything looks just now; null while the pages are at rest. */
    private fun turning(): Pair<TurnView, TurnLook>? {
        val side = if (turn.turned > 0f) Side.RIGHT else Side.LEFT
        val arriving = views.firstOrNull { it.side == side }?.takeIf { turn.turned != 0f } ?: return null
        val pages = PagesTurned(base.pages.size, arriving.pages.size)
        val kept = base.pages.count { it in arriving.pages }
        return arriving to lookOf(Turning(effect, side, abs(turn.turned), pages, forward, kept))
    }

    /** How the page at [index] of [view] looks just now. A view that is not part of the turn is not seen. */
    fun sheetOf(view: TurnView, index: Int): Sheet {
        val (arriving, look) = turning() ?: return if (view === base) Sheet() else UNSEEN
        return when {
            view === base -> look.leaving[index]
            view === arriving -> look.arriving[index]
            else -> UNSEEN
        }
    }

    /** How high [view] lies among the views on screen; null when it is not on screen at all. */
    fun depthOf(view: TurnView): Float? {
        val (arriving, look) = turning() ?: return ABOVE.takeIf { view === base }
        return when {
            view === base -> if (look.arrivingOnTop) BELOW else ABOVE
            view === arriving -> if (look.arrivingOnTop) ABOVE else BELOW
            else -> null
        }
    }

    private companion object {
        val UNSEEN = Sheet(strength = 0f)
        const val ABOVE = 1f
        const val BELOW = 0f
    }
}
