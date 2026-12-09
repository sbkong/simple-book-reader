package com.irochi.simplebookreader.engine.epub

import android.content.Context
import androidx.lifecycle.lifecycleScope
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.MarkedText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.publication.Locator

/** The reader's highlights in one open EPUB: drawn over the text, made from selected words, and tapped. */
class EpubMarks internal constructor(private val content: EpubContent) {
    private val markedTexts = MutableSharedFlow<MarkedText>(extraBufferCapacity = 1)
    private val tappedMarks = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private var marks: List<EpubHighlight> = emptyList()
    private var pages: EpubNavigatorFragment? = null
    private val markTapped = object : DecorableNavigator.Listener {
        override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean =
            tappedMarks.tryEmit(event.decoration.id)
    }

    /** Words the reader selected and chose to highlight or write a note about. */
    val marked: Flow<MarkedText> get() = markedTexts

    /** The id of a highlight the reader tapped. */
    val tapped: Flow<String> get() = tappedMarks

    /** Draws these highlights over the text, replacing the ones drawn before. They stay when the pages come back. */
    fun show(highlights: List<EpubHighlight>) {
        marks = highlights
        draw()
    }

    /** The pages were put on screen: the highlights are drawn on them and taps on them are heard. */
    internal fun shownIn(fragment: EpubNavigatorFragment) {
        pages = fragment
        fragment.addDecorationListener(MARKS, markTapped)
        draw()
    }

    /** The reader picked something from the menu that appears over selected words. */
    internal fun selectionChosen(choice: SelectionChoice) {
        val shown = pages?.takeIf { it.isAdded } ?: return
        shown.lifecycleScope.launch {
            val selected = shown.currentSelection()
            shown.clearSelection()
            act(choice, selected?.locator, shown.requireContext())
        }
    }

    /**
     * Copies the selected words, or reports them as marked, with a note wanted when that was the
     * choice. Nothing happens when no words were selected after all.
     */
    private fun act(choice: SelectionChoice, selected: Locator?, context: Context) {
        val words = selected?.text?.highlight.orEmpty()
        if (selected == null || words.isBlank()) return
        if (choice == SelectionChoice.COPY) {
            copyToClipboard(context, words)
        } else {
            val note = choice == SelectionChoice.NOTE
            markedTexts.tryEmit(MarkedText(selected.toLocation(), words, content.chapterOf(selected), note))
        }
    }

    /** For tests: runs a script in the page on screen, to select words or look at what is drawn. */
    internal suspend fun script(javascript: String): String? = pages?.evaluateJavascript(javascript)

    private fun draw() {
        val shown = pages?.takeIf { it.isAdded } ?: return
        val drawn = marks.mapNotNull { mark ->
            val style = Decoration.Style.Highlight(tint = mark.color.tint)
            mark.location.toLocator()?.let { Decoration(mark.id, it, style) }
        }
        shown.lifecycleScope.launch { shown.applyDecorations(drawn, group = MARKS) }
    }

    private companion object {
        const val MARKS = "marks"
    }
}
