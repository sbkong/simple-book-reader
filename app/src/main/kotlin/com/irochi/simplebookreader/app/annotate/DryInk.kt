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
    Box(modifier) { DryInk(Dry(shownHere(page, state, dry = true), part, live = null, enlarged), state.pens) }
}

/** What has been drawn and not yet saved, and the line a finger is drawing the ordinary way. */
internal class Dry(
    val waiting: List<PageAnnotation>,
    val part: ContentBounds,
    val live: Pair<List<Offset>, Tool>?,
    val enlarged: Boolean = false,
) {
    val place: PagePlacement get() = PagePlacement(part)
}

@Composable
internal fun BoxScope.DryInk(dry: Dry, pens: Pens) {
    var room by remember { mutableStateOf(IntSize.Zero) }
    val paper = LocalPaper.current
    val shown = remember(dry.waiting, paper) { asMarkedOn(paper, dry.waiting) }
    // An enlarged page is drawn line by line, which stays sharp; pictures are for the page at its own size.
    val wanted = InkWanted(shown, dry.place, if (dry.enlarged) IntSize.Zero else room)
    val kept by inkPictureOf(wanted, dry.part)
    Canvas(Modifier.matchParentSize().onSizeChanged { room = it }) {
        drawKept(kept, wanted)
        drawLive(dry.live, pens, dry.place)
    }
}

/**
 * What this layer shows of what has been drawn on [page]. Without [dry] that is shown by whoever
 * lays this layer over the page, and only the line being drawn is shown here.
 */
@Composable
internal fun shownHere(page: PageIndex, state: DeskState, dry: Boolean): List<PageAnnotation> {
    val picked = state.selection?.takeIf { it.page == page }
    return remember(state.drafts.pending, picked, state.tapesLifted, dry) {
        if (dry) shownOn(page, state) else emptyList()
    }
}
