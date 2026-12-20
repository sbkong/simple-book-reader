package com.irochi.simplebookreader.app.epub

import androidx.compose.runtime.getValue
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.other
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The words of the text under a line drawn on the screen, and what is done with them once they are marked. */
internal class Words(
    private val inked: StrokesOnScreen,
    private val scope: CoroutineScope,
    private val onMarked: (MarkedText) -> Unit,
) {
    /** The words from where a line [along] these points began to where it ended; null when none lie there. */
    suspend fun under(along: List<PagePoint>): WordsOnScreen? {
        val screen = inked.screen ?: return null
        return inked.wordsBetween(screen.pixelOf(along.first()), screen.pixelOf(along.last()))
    }

    /** The boxes around [words] on the desk's page. */
    fun boxesOf(words: WordsOnScreen): List<ContentBounds> {
        val screen = inked.screen ?: return emptyList()
        return words.boxes.mapNotNull { box ->
            between(screen.onPage(box.left, box.top), screen.onPage(box.right, box.bottom))
        }
    }

    /** The box from one corner to the other; none where a corner lies off the page or the box is nothing. */
    private fun between(from: PagePoint?, to: PagePoint?): ContentBounds? {
        if (from == null || to == null) return null
        return if (from.x < to.x && from.y < to.y) ContentBounds(from.x, from.y, to.x, to.y) else null
    }

    /** The words under a line [along] these points become a highlight. */
    fun mark(along: List<PagePoint>) {
        scope.launch {
            val words = under(along) ?: return@launch
            onMarked(MarkedText(words.location, words.text, chapter = null, wantsNote = false))
        }
    }

    /** The word [at] a spot becomes a highlight the reader is asked to write a note about; none where no letter is. */
    fun note(at: PagePoint) {
        val screen = inked.screen ?: return
        val (x, y) = screen.pixelOf(at)
        scope.launch { inked.letterAt(x, y)?.wordAround()?.let(onMarked) }
    }
}

/** What drawing on the screen does: lines go to the desk, and marked text becomes a highlight of the book's own. */
internal class ScreenInk(
    private val desk: AnnotationDesk,
    private val words: Words,
    /** The book's own marks, among which marked text is kept. */
    override val marksKept: Any? = null,
) : InkActions {
    override fun drew(annotation: PageAnnotation) {
        desk.drew(annotation)
    }

    /** Lines drawn in one go are one step to take back. */
    override fun drewTogether(annotations: List<PageAnnotation>) {
        desk.drewTogether(annotations)
    }

    override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) {
        desk.eraseAt(page, at, pageAspect, starts)
    }

    override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = words.mark(listOf(from, to))

    override fun markTextAlong(page: PageIndex, along: List<PagePoint>) = words.mark(along)

    override suspend fun textAlong(page: PageIndex, along: List<PagePoint>): List<ContentBounds> =
        words.under(along)?.let(words::boxesOf).orEmpty()

    /** A note on an EPUB is written about words: the note tool asks for one about the word it touches. */
    override fun askNote(page: PageIndex, at: PagePoint) = words.note(at)
}
