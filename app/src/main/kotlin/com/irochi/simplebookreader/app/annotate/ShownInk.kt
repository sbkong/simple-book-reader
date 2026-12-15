package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.covers
import com.irochi.simplebookreader.domain.annotation.flipped
import com.irochi.simplebookreader.domain.reading.ContentBounds

/**
 * What the page shows of the reader's annotations: all of them but the lines picked out, which the
 * selection draws itself so that they follow the finger, on this page and, where a stroke picked
 * runs on over another, on that one; and tapes that cover as see-through ones
 * while the tapes are lifted.
 */
internal fun shownOn(page: PageIndex, state: DeskState): List<PageAnnotation> {
    val picked = state.selection?.let { if (it.page == page) it.drawn else it.besideOn(page) }.orEmpty()
    val shown = state.drafts.pendingOn(page).filter { drawn -> picked.none { it === drawn } }
    return if (state.tapesLifted) shown.map(::lifted) else shown
}

private fun lifted(annotation: PageAnnotation): PageAnnotation {
    val covers = (annotation as? PageAnnotation.Ink)?.stroke?.covers == true
    return if (covers) annotation.flipped() else annotation
}

/**
 * Whether the finger only touched, without drawing: it never went further from where it landed
 * than a small part of the page's width. A finger that touches is seldom perfectly still.
 */
internal fun isTouch(spots: List<Offset>, pageWidth: Float): Boolean =
    spots.all { (it - spots.first()).getDistance() <= pageWidth * TOUCH_ROOM }

private const val TOUCH_ROOM = 0.01f

/** A picture of annotations alone, to lay exactly over a picture of the [part] of their page. */
@Composable
fun AnnotationsPicture(annotations: List<PageAnnotation>, part: ContentBounds, modifier: Modifier = Modifier) {
    val place = PagePlacement(part)
    Canvas(modifier) { annotations.forEach { draw(it, place) } }
}
