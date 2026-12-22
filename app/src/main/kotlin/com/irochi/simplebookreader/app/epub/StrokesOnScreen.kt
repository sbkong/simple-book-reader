package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkLaid
import com.irochi.simplebookreader.app.annotate.InkPicture
import com.irochi.simplebookreader.app.annotate.InkWanted
import com.irochi.simplebookreader.app.annotate.LocalInkLaid
import com.irochi.simplebookreader.app.annotate.PagePlacement
import com.irochi.simplebookreader.app.annotate.StillInk
import com.irochi.simplebookreader.app.annotate.painted
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.PageLying
import com.irochi.simplebookreader.domain.annotation.ShownStroke
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.annotation.strokesShownOn
import com.irochi.simplebookreader.domain.reading.Paper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The look kept strokes are drawn in when a picture is made of them: the paper, and how fine the screen is. */
internal class InkLook(val paper: Paper, val density: Density)

/** Kept strokes painted as a picture the size of the pages, and how what marks among them is laid on the pages. */
internal class InkOver(val picture: InkPicture, val marks: BlendMode)

/**
 * The strokes kept in an EPUB as they lie on the screen just now, for a layer of our own over the
 * pages to draw. The pages are asked where each stroke's letter stands; when they turn, or their
 * text is set anew, they are asked again. Until the answer is in, a stroke is not shown rather
 * than shown where it no longer belongs.
 */
@Stable
internal class StrokesOnScreen(private val pages: InkPages, private val betweenAsks: Long = BETWEEN_ASKS_MILLIS) {
    /** The strokes on screen now, each with the kept stroke it was shown from. */
    var shown: List<ShownStroke> by mutableStateOf(emptyList())
        private set

    /** The screen as the page they lie on; null until the pages have said where anything stands. */
    var screen: InkScreen? by mutableStateOf(null)
        private set

    /** How large the pages are on screen, in pixels. */
    var size: IntSize by mutableStateOf(IntSize.Zero)

    /** What is kept: every stroke of the book. */
    var kept: List<TiedStroke> = emptyList()

    /** The look a picture of the strokes is painted in. */
    var look: InkLook? = null

    /** How the page lay when the strokes were last put on screen; null once it has been turned, until it is at rest. */
    var lying: PageLying? by mutableStateOf(null)
        private set

    /** Everything a desk needs to know of the screen just now. */
    val now: OnScreen get() = OnScreen(screen, lying, shown)
    private val asking = Mutex()

    /** How the pages lay when they were turned, until the strokes are on screen again. */
    private var left: PageLying? = null

    /** Counts the times pages just turned answered as they lay before, and the strokes were left off for it. */
    var early: Int by mutableIntStateOf(0)
        private set

    /** The pages have just been turned: where the strokes were is no longer where they belong. */
    fun unsettle() {
        left = lying ?: left
        lying = null
        shown = emptyList()
    }

    /**
     * Asks the pages where the letters stand and puts the strokes there. When the page turns out
     * to lie otherwise than it did, what was shown goes at once. Unless the caller is [sure] the
     * pages have come to rest, they are asked until they give the same answer twice. A caller who
     * is sure has just turned them: they go in their own time, and an answer given at once may be
     * of the pages left. Then nothing is put on screen, and [early] tells that the strokes wait
     * for the pages to say where they are.
     */
    suspend fun settle(sure: Boolean = false) = asking.withLock {
        if (size.width == 0 || size.height == 0) return@withLock
        val strokes = kept
        val first = pages.lettersNow(strokes.map { it.location })
        if (first?.lying != lying) shown = emptyList()
        when {
            !sure -> put(strokes, agreed(strokes, first))
            asTheyWere(first) -> early++
            else -> put(strokes, first)
        }
    }

    /** Whether the pages, in an answer they gave, lie as they did when they were turned: they have not turned yet. */
    private fun asTheyWere(answer: LettersNow?): Boolean = answer != null && answer.lying == left

    /**
     * Turned pages that answered as they lay before say where they are once they have turned, and
     * the strokes are put on screen then. Should they not have said so [after] so many
     * milliseconds, the strokes come back all the same.
     */
    suspend fun backShouldThePagesNotSay(after: Long) {
        if (early == 0) return
        delay(after)
        if (lying == null) settle()
    }

    /** The answer the pages give twice running, or the last one when they never do. */
    private suspend fun agreed(strokes: List<TiedStroke>, first: LettersNow?): LettersNow? {
        var last = first
        repeat(MOST_ASKS) {
            delay(betweenAsks)
            val now = pages.lettersNow(strokes.map { it.location })
            if (now == last) return now
            last = now
        }
        return last
    }

    private fun put(strokes: List<TiedStroke>, now: LettersNow?) {
        val page = InkScreen(size.width.toFloat(), size.height.toFloat())
        lying = now?.lying
        left = null
        screen = page
        shown = if (now == null) emptyList() else strokesShownOn(page, strokes, now)
    }

    /** Whether some of the stroke kept as [id] lies on the screen just now, not only on the page beside it. */
    fun sees(id: String): Boolean {
        val there = shown.firstOrNull { it.kept.id == id }?.shown?.stroke?.points.orEmpty()
        return screen?.shows(there) == true
    }

    /** The letter nearest a spot of the screen, as the pages have it. */
    suspend fun letterAt(x: Float, y: Float) = pages.letterAt(x, y)

    /** The words of the text between two spots of the screen, as the pages have them. */
    suspend fun wordsBetween(from: Pair<Float, Float>, to: Pair<Float, Float>) = pages.wordsBetween(from, to)

    /** The strokes on screen as a picture to lay over a picture of the pages; null when there are none. */
    fun inkOver(): InkOver? {
        val page = screen
        val seen = look
        if (page == null || seen == null || shown.isEmpty()) return null
        val drawn = LAID.asDrawnOn(seen.paper, shown.map { it.shown })
        val place = PagePlacement(page.shown, LAID.marks(seen.paper))
        return InkOver(painted(InkWanted(drawn, place, size), seen.density), place.marks)
    }

    private companion object {
        const val BETWEEN_ASKS_MILLIS = 20L
        const val MOST_ASKS = 8
        val LAID = InkLaid.OVER_A_PAGE_IN_ITS_LOOK
    }
}

/** Longer than the pages take to come to another place of the book and say so. */
private const val BACK_AFTER_MILLIS = 600L

/**
 * Keeps [inked] in step with the pages of the book open in [session]: its strokes are put on
 * screen anew whenever the pages are as large as they were not, or [lies], whatever tells that
 * the page may lie otherwise now, has changed; and they go when the pages are sent elsewhere.
 */
@Composable
internal fun InStepWithThePages(inked: StrokesOnScreen, session: EpubSession, lies: Any) {
    val look = InkLook(LocalPaper.current, LocalDensity.current)
    SideEffect { inked.look = look }
    LaunchedEffect(inked, inked.size, lies) { inked.settle() }
    LaunchedEffect(inked, inked.early) { inked.backShouldThePagesNotSay(BACK_AFTER_MILLIS) }
    LaunchedEffect(inked, session) {
        // Sent elsewhere, the pages say where they are once they are there: the strokes are put on
        // screen anew then. Should they never say so, having been there already, the strokes come back.
        session.leaving.collectLatest {
            inked.unsettle()
            delay(BACK_AFTER_MILLIS)
            inked.settle()
        }
    }
}

/** The kept strokes drawn over the pages where they lie just now, by the code that draws them in a book with pages. */
@Composable
internal fun BoxScope.KeptInk(inked: StrokesOnScreen) {
    val page = inked.screen ?: return
    val shown = inked.shown
    val state = remember(shown) { DeskState(drafts = Drafts.waiting(shown.map { it.shown })) }
    CompositionLocalProvider(LocalInkLaid provides InkLaid.OVER_A_PAGE_IN_ITS_LOOK) {
        StillInk(InkScreen.PAGE, page.shown, state, Modifier.matchParentSize().testTag(EpubTags.KEPT_INK))
    }
}
