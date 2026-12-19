package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.reading.ContentBounds

/** What is drawn on a page as it stands, for a page on its way in or out, which takes no touches. */
@Composable
fun StillInk(
    page: PageIndex,
    part: ContentBounds,
    state: DeskState,
    modifier: Modifier = Modifier,
    enlarged: Boolean = false,
) {
    val shown = shownHere(page, state, dry = true)
    // What the reader asked to be shown where it is blinks: it is not drawn for as long as a blink lasts.
    val pointed = LocalPointedOut.current
    val out = pointed?.out.orEmpty()
    val left = remember(shown, out) { pointed?.leftOf(shown) ?: shown }
    Box(modifier) { DryInk(Dry(left, part, live = null, enlarged)) }
}

/** What has been drawn and not yet saved, and the line a finger is drawing the ordinary way. */
internal class Dry(
    val waiting: List<PageAnnotation>,
    val part: ContentBounds,
    val live: LiveLine?,
    val enlarged: Boolean = false,
    /** What the tool leaves of the line being drawn; nothing, where no line is drawn here. */
    val linesOf: LinesOf = { _, _, _ -> emptyList() },
) {
    val place: PagePlacement get() = PagePlacement(part)

    /** Where things lie on the page, with what marks laid on it as [marks] says. */
    fun placeWith(marks: BlendMode): PagePlacement = PagePlacement(part, marks)
}

/** [marking] is the text the text highlighter would mark if it lifted now, drawn as it will be kept. */
@Composable
internal fun BoxScope.DryInk(dry: Dry, marking: PageAnnotation? = null) {
    var room by remember { mutableStateOf(IntSize.Zero) }
    val paper = LocalPaper.current
    val laid = LocalInkLaid.current
    val shown = remember(dry.waiting, paper, laid) { laid.asDrawnOn(paper, dry.waiting) }
    val place = dry.placeWith(laid.marks(paper))
    // An enlarged page is drawn line by line, which stays sharp; pictures are for the page at its own size.
    val wanted = InkWanted(shown, place, if (dry.enlarged) IntSize.Zero else room)
    val kept by inkPictureOf(wanted, dry.part)
    Canvas(Modifier.matchParentSize().onSizeChanged { room = it }) {
        drawKept(kept, wanted)
        laid.asDrawnOn(paper, listOfNotNull(marking)).forEach { draw(it, place) }
        drawLive(dry.live?.let { LiveLine(it.spots, it.tool, paper) }, dry.linesOf, dry.place)
    }
}

/**
 * What this layer shows of what has been drawn on [page]. Without [dry] that is shown by whoever
 * lays this layer over the page, and only the line being drawn is shown here.
 */
@Composable
internal fun shownHere(page: PageIndex, state: DeskState, dry: Boolean): List<PageAnnotation> {
    val picked = state.selection
    return remember(state.drafts.pending, picked, state.tapesLifted, dry) {
        if (dry) shownOn(page, state) else emptyList()
    }
}
