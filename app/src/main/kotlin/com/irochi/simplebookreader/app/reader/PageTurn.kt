package com.irochi.simplebookreader.app.reader

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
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
import kotlin.math.roundToInt

/**
 * How far the pages of a book are turned at this moment. The pages on screen are laid out from
 * [base]; a finger pulls them part of the way toward what lies beside them, and when the page
 * being read changes they turn the rest of the way and [base] follows.
 */
@Stable
internal class PageTurn(first: PageIndex, private val scope: CoroutineScope) {
    var base by mutableStateOf(first)
        private set

    /** Toward the right above 0, toward the left below it; at 1 or -1 the turn is done. */
    var turned by mutableFloatStateOf(0f)
        private set

    private var settling: Job? = null

    /** A finger has pulled the pages this share of the way; they go only toward [sides], where more pages lie. */
    fun pull(share: Float, sides: Set<Side>) {
        settling?.cancel()
        turned = share.coerceIn(if (Side.LEFT in sides) -1f else 0f, if (Side.RIGHT in sides) 1f else 0f)
    }

    /** The finger let go without turning the page: the pages fall back. */
    fun letGo() {
        if (turned == 0f) return
        settling?.cancel()
        settling = scope.launch { glideTo(0f) }
    }

    /**
     * The page being read is now [page]. When that is one turn [toward] a side, the pages turn the
     * rest of the way there; after a jump, or without an effect, they are simply there.
     */
    suspend fun arriveAt(page: PageIndex, toward: Side?) {
        settling?.cancel()
        when {
            page == base -> glideTo(0f)
            toward != null -> glideTo(if (toward == Side.RIGHT) 1f else -1f)
        }
        Snapshot.withMutableSnapshot {
            base = page
            turned = 0f
        }
    }

    private suspend fun glideTo(end: Float) {
        val millis = (TURN_MILLIS * abs(end - turned)).roundToInt()
        animate(turned, end, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { value, _ -> turned = value }
    }

    private companion object {
        /** How long a whole turn takes; one begun by the finger takes what is left of it. */
        const val TURN_MILLIS = 380
    }
}

/**
 * One of the views a turn goes between: its pages from left to right, and the side of the view
 * being read that it lies on. That view itself lies on no side.
 */
internal class TurnView(val anchor: PageIndex, val pages: List<PageIndex>, val side: Side?)

/** The view at [base] and, when pages turn with an effect, the views one turn to either side of it. */
internal fun viewsAround(base: PageIndex, reading: ReaderState.Reading, effect: TurnEffect): List<TurnView> {
    val count = reading.book.pageCount
    val layout = reading.layout
    fun view(anchor: PageIndex, side: Side?) =
        TurnView(anchor, layout.direction.leftToRight(visiblePages(anchor, count, layout.mode)), side)
    val beside = Side.entries.filter { effect != TurnEffect.NONE }
        .mapNotNull { side -> anchorToward(side, base, count, layout)?.let { view(it, side) } }
    return beside + view(base, null)
}

/** The views on screen and how each of their pages looks while [turn] is where it is. */
internal class TurnScene(
    val turn: PageTurn,
    val views: List<TurnView>,
    private val effect: TurnEffect,
    private val forward: Side,
) {
    val base: TurnView = views.first { it.side == null }

    /** The sides more pages lie on. */
    val sides: Set<Side> = views.mapNotNull { it.side }.toSet()

    /** The view being turned to and how everything looks just now; null while the pages are at rest. */
    private fun turning(): Pair<TurnView, TurnLook>? {
        val side = if (turn.turned > 0f) Side.RIGHT else Side.LEFT
        val arriving = views.firstOrNull { it.side == side }?.takeIf { turn.turned != 0f } ?: return null
        val pages = PagesTurned(base.pages.size, arriving.pages.size)
        return arriving to lookOf(Turning(effect, side, abs(turn.turned), pages, forward))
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
