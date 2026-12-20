package com.irochi.simplebookreader.app.epub

import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.InkStamp
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageLying
import com.irochi.simplebookreader.domain.annotation.ShownStroke
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.annotation.changesSince
import com.irochi.simplebookreader.domain.annotation.middleOn
import com.irochi.simplebookreader.domain.annotation.tiedTo
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubTypography

/**
 * What lies on an EPUB's screen just now: the screen as the page the strokes lie on, how the
 * pages lie, and the kept strokes put on it. Without a [screen] the pages have not yet said where
 * anything stands; without [lying] they have just been turned and are not at rest.
 */
internal data class OnScreen(val screen: InkScreen?, val lying: PageLying?, val shown: List<ShownStroke>)

/**
 * Where a desk keeps what is drawn on an EPUB. A desk works on a page; here the page is the
 * screen, and what waits on it are the kept strokes whose letters stand on it [now]. What the
 * desk makes of them is set against what it was handed: a stroke no longer there is forgotten,
 * and a line that is new, moved or restyled is tied to the letter nearest its middle and kept.
 * A line where the pages have no letter cannot be kept. Nothing but drawn lines is kept here.
 */
internal class EpubInkJournal(
    private val strokes: TiedStrokes,
    private val pages: InkPages,
    private val stamp: MarkStamp = MarkStamp(),
    private val now: () -> OnScreen,
) : AnnotationJournal {
    /** What the desk was last handed, with what has been written since: what it has on its page. */
    private var held = OnScreen(null, null, emptyList())

    /** The strokes the desk was handed and every one written since, also those taken away again. */
    private var known = emptySet<String>()

    /** How the text is set just now, kept with each stroke tied from here on. */
    var setAs: EpubTypography? = null

    /**
     * Whether the desk has nothing to learn from what the pages show: they lie as they did, and
     * show no stroke it does not know. Its own writing comes back from the store a moment later,
     * put on screen anew by a hair not where it was drawn, and what it wrote and took away since
     * comes later still: none of that is to be handed to it again, or a line just drawn would go
     * and come back, and no step could be undone.
     */
    fun holds(shown: OnScreen): Boolean =
        shown.lying != null && shown.lying == held.lying && shown.shown.all { it.kept.id in known }

    override suspend fun waiting(book: BookId): List<PageAnnotation> {
        held = now()
        known = held.shown.map { it.kept.id }.toSet()
        return held.shown.map { it.shown }
    }

    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) {
        val screen = held.screen ?: return
        val changes = changesSince(held.shown, waiting)
        if (changes.none) return
        val fresh = changes.fresh.mapNotNull { line ->
            val (x, y) = line.middleOn(screen)
            pages.letterAt(x, y)?.let { letter ->
                ShownStroke(line.tiedTo(letter, screen, InkStamp(stamp.newId(), stamp.now()), setAs), line)
            }
        }
        // Held before it is written: what comes back from the store finds it known already.
        held = held.copy(shown = held.shown.filterNot { it.kept.id in changes.gone } + fresh)
        known = known + fresh.map { it.kept.id }
        if (changes.gone.isNotEmpty() || fresh.isNotEmpty()) strokes.change(book, changes.gone, fresh.map { it.kept })
    }
}
