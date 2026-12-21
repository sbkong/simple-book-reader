package com.irochi.simplebookreader.app.annotate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter

/**
 * The text the text highlighter would mark on this page if it lifted now, to show while it is
 * dragged: the letters themselves, line of text by line of text, and not the straight way from
 * where it landed to where it is. So the reader sees how far down the page the mark reaches
 * before letting go. Null with any other tool, and while nothing would be marked.
 *
 * Looking the text up takes a moment, so what is shown is what the line had run over at the last
 * look. It stays after the highlighter lifts until the mark itself is kept, so nothing blinks,
 * and is gone at the latest when the next line begins.
 */
@Composable
internal fun textBeingMarked(tool: Tool, live: List<Offset>, finger: FingerOn, picture: IntSize): PageAnnotation? {
    if (tool != Tool.TEXT_HIGHLIGHTER) return null
    var marked by remember { mutableStateOf<PageAnnotation?>(null) }
    val line by rememberUpdatedState(live)
    val now by rememberUpdatedState(finger to picture)
    // The line whose mark has been kept: a look at it that comes in afterwards shows nothing again.
    var kept by remember { mutableStateOf<List<Offset>?>(null) }
    LaunchedEffect(Unit) {
        // The newest line waits while one is looked up; those in between are passed over.
        snapshotFlow { line }.filter { it.size > 1 }.conflate().collect { spots ->
            val found = now.first.wouldMark(spots, now.second)
            if (line.isNotEmpty() && spots !== kept) marked = found
        }
    }
    LaunchedEffect(finger.ink.state.drafts.pending, finger.ink.actions.marksKept) {
        marked = null
        kept = line
    }
    LaunchedEffect(live.isEmpty()) { if (live.isNotEmpty()) marked = null }
    return marked
}

/** What the text highlighter, dragged through [spots] of this page's picture, would mark; null when nothing. */
internal suspend fun FingerOn.wouldMark(spots: List<Offset>, picture: IntSize): PageAnnotation? {
    val along = textLine(spots, picture)
    val boxes = if (along.isEmpty()) emptyList() else ink.actions.textAlong(page, along)
    return if (boxes.isEmpty()) null else PageAnnotation.Highlight(page, boxes, pens.markerInk)
}

/**
 * The line the text is looked up along: the first stretch of [spots] that lies on the page's
 * picture, as points of the page, thinned; empty when that is less than a line.
 */
internal fun FingerOn.textLine(spots: List<Offset>, picture: IntSize): List<PagePoint> {
    val onPicture = partsInside(DrawnLine(spots), picture).firstOrNull()?.spots.orEmpty()
    val onPage = onPicture.map { place.onPage(it, picture) }
    return if (onPage.size >= 2) thinned(onPage) else emptyList()
}

/** No more than [MOST_LOOKED_UP] of the points, evenly taken, with the first and the last among them. */
private fun thinned(points: List<PagePoint>): List<PagePoint> {
    val step = (points.size + MOST_LOOKED_UP - 1) / MOST_LOOKED_UP
    return points.filterIndexed { index, _ -> index % step == 0 || index == points.lastIndex }
}

/** Looking a point up in the book's text takes a moment; a line is looked up at no more points than this. */
private const val MOST_LOOKED_UP = 48
