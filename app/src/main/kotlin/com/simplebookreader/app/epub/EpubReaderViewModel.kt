package com.simplebookreader.app.epub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.Library
import com.simplebookreader.domain.reading.EpubFont
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubLocations
import com.simplebookreader.domain.reading.EpubTypography
import com.simplebookreader.domain.reading.LineSpacing
import com.simplebookreader.domain.reading.TypographySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EpubReaderState {
    data object Loading : EpubReaderState

    data object Missing : EpubReaderState

    /** [place] is where the reader is, or null at the very beginning of a book never read. */
    data class Reading(
        val book: Book,
        val place: EpubLocation?,
        val typography: EpubTypography,
    ) : EpubReaderState {
        /** How far through the book the reader is. */
        val percent: Int get() = place?.percent ?: 0
    }
}

/** What the reader can change about how EPUB text is set. The choice applies to every EPUB. */
interface TextChoices {
    fun larger()

    fun smaller()

    fun use(font: EpubFont)

    fun use(spacing: LineSpacing)
}

class EpubReaderViewModel(
    private val bookId: BookId,
    library: Library,
    private val places: EpubLocations,
    private val settings: TypographySettings,
) : ViewModel(), TextChoices {
    private val mutableState = MutableStateFlow<EpubReaderState>(EpubReaderState.Loading)
    val state: StateFlow<EpubReaderState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            mutableState.value = opened(library.find(bookId))
            followTheSharedTextSetting()
        }
    }

    private suspend fun opened(book: Book?): EpubReaderState =
        if (book == null) {
            EpubReaderState.Missing
        } else {
            EpubReaderState.Reading(book, places.locationOf(bookId), settings.typography().first())
        }

    private suspend fun followTheSharedTextSetting() {
        settings.typography().collect { chosen -> whileReading { it.copy(typography = chosen) } }
    }

    /** The reader turned a page or followed a link. */
    fun moved(location: EpubLocation) {
        if (mutableState.value !is EpubReaderState.Reading) return
        whileReading { it.copy(place = location) }
        viewModelScope.launch { places.save(bookId, location) }
    }

    override fun larger() = choose { it.larger() }

    override fun smaller() = choose { it.smaller() }

    override fun use(font: EpubFont) = choose { it.copy(font = font) }

    override fun use(spacing: LineSpacing) = choose { it.copy(lineSpacing = spacing) }

    private fun choose(change: (EpubTypography) -> EpubTypography) {
        val reading = mutableState.value as? EpubReaderState.Reading ?: return
        viewModelScope.launch { settings.save(change(reading.typography)) }
    }

    private fun whileReading(change: (EpubReaderState.Reading) -> EpubReaderState.Reading) {
        mutableState.update { if (it is EpubReaderState.Reading) change(it) else it }
    }
}
