package com.simplebookreader.app.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.Library
import com.simplebookreader.domain.reading.ReadingPositions
import com.simplebookreader.domain.reading.nextPage
import com.simplebookreader.domain.reading.previousPage
import com.simplebookreader.domain.reading.startingPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ReaderState {
    data object Loading : ReaderState

    data object Missing : ReaderState

    data class Reading(val book: Book, val page: PageIndex) : ReaderState
}

class ReaderViewModel(
    private val bookId: BookId,
    library: Library,
    private val positions: ReadingPositions,
) : ViewModel() {
    private val mutableState = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val book = library.find(bookId)
            mutableState.value = if (book == null) {
                ReaderState.Missing
            } else {
                ReaderState.Reading(book, startingPage(positions.pageOf(bookId), book.pageCount))
            }
        }
    }

    fun next() = turn { nextPage(it.page, it.book.pageCount) }

    fun previous() = turn { previousPage(it.page) }

    private fun turn(destination: (ReaderState.Reading) -> PageIndex) {
        val reading = mutableState.value as? ReaderState.Reading ?: return
        val page = destination(reading)
        if (page == reading.page) return
        mutableState.value = reading.copy(page = page)
        viewModelScope.launch { positions.save(bookId, page) }
    }
}
