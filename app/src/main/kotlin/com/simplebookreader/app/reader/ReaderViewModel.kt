package com.simplebookreader.app.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.Library
import com.simplebookreader.domain.reading.PageFit
import com.simplebookreader.domain.reading.PageTurnDirection
import com.simplebookreader.domain.reading.ReadingLayout
import com.simplebookreader.domain.reading.ReadingLayouts
import com.simplebookreader.domain.reading.ReadingPositions
import com.simplebookreader.domain.reading.ViewMode
import com.simplebookreader.domain.reading.anchorOf
import com.simplebookreader.domain.reading.nextAnchor
import com.simplebookreader.domain.reading.previousAnchor
import com.simplebookreader.domain.reading.startingPage
import com.simplebookreader.domain.reading.visiblePages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ReaderState {
    data object Loading : ReaderState

    data object Missing : ReaderState

    /** [page] is the first page on screen; [visible] is everything on screen, in reading order. */
    data class Reading(val book: Book, val page: PageIndex, val layout: ReadingLayout) : ReaderState {
        val visible: List<PageIndex> get() = visiblePages(page, book.pageCount, layout.mode)
    }
}

class ReaderViewModel(
    private val bookId: BookId,
    library: Library,
    private val positions: ReadingPositions,
    private val layouts: ReadingLayouts,
) : ViewModel(), ViewChoices {
    private val mutableState = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val book = library.find(bookId)
            mutableState.value = if (book == null) ReaderState.Missing else opened(book)
        }
    }

    fun next() = turn { nextAnchor(it.page, it.book.pageCount, it.layout.mode) }

    fun previous() = turn { previousAnchor(it.page, it.book.pageCount, it.layout.mode) }

    /** Jumps to the view that shows [page]. */
    fun goTo(page: PageIndex) = turn { anchorOf(page, it.book.pageCount, it.layout.mode) }

    /** Changes how many pages are on screen, keeping the page being read visible. */
    override fun show(mode: ViewMode) = change { reading ->
        reading.copy(
            layout = reading.layout.copy(mode = mode),
            page = anchorOf(reading.page, reading.book.pageCount, mode),
        )
    }

    override fun read(direction: PageTurnDirection) =
        change { it.copy(layout = it.layout.copy(direction = direction)) }

    override fun cropMargins(crop: Boolean) = change { it.copy(layout = it.layout.copy(cropMargins = crop)) }

    override fun fit(fit: PageFit) = change { it.copy(layout = it.layout.copy(fit = fit)) }

    private suspend fun opened(book: Book): ReaderState.Reading {
        val layout = layouts.layoutOf(bookId) ?: ReadingLayout.DEFAULT
        val page = anchorOf(startingPage(positions.pageOf(bookId), book.pageCount), book.pageCount, layout.mode)
        return ReaderState.Reading(book, page, layout)
    }

    private fun turn(destination: (ReaderState.Reading) -> PageIndex) = change { it.copy(page = destination(it)) }

    /** Applies a change to what is being read and remembers whatever part of it changed. */
    private fun change(transform: (ReaderState.Reading) -> ReaderState.Reading) {
        val before = mutableState.value as? ReaderState.Reading ?: return
        val after = transform(before)
        mutableState.value = after
        viewModelScope.launch {
            if (after.page != before.page) positions.save(bookId, after.page)
            if (after.layout != before.layout) layouts.save(bookId, after.layout)
        }
    }
}
