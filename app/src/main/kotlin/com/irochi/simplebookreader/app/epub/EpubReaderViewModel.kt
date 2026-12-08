package com.irochi.simplebookreader.app.epub

import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import com.irochi.simplebookreader.app.AppContainer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubLocations
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.TypographySettings
import com.irochi.simplebookreader.domain.reading.apply
import com.irochi.simplebookreader.domain.reading.bookmarksNear
import com.irochi.simplebookreader.domain.reading.toggleLocation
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
        val bookmarks: List<Bookmark>,
    ) : EpubReaderState {
        /** How far through the book the reader is. */
        val percent: Int get() = place?.percent ?: 0

        /** True when the place being read has a bookmark. */
        val bookmarked: Boolean get() = place?.let { bookmarksNear(bookmarks, it).isNotEmpty() } ?: false
    }
}

/** What the reader can change about how EPUB text is set. The choice applies to every EPUB. */
interface TextChoices {
    fun larger()

    fun smaller()

    fun use(font: EpubFont)

    fun use(spacing: LineSpacing)
}

/** Everything an EPUB keeps on the device. */
class EpubStorage(
    val library: Library,
    val places: EpubLocations,
    val settings: TypographySettings,
    val bookmarks: Bookmarks,
) {
    /** The book as it was left, with the text setting shared by every EPUB. */
    suspend fun open(bookId: BookId): EpubReaderState {
        val book = library.find(bookId) ?: return EpubReaderState.Missing
        return EpubReaderState.Reading(book, places.locationOf(bookId), settings.typography().first(), emptyList())
    }
}

@HiltViewModel(assistedFactory = EpubReaderViewModel.Factory::class)
class EpubReaderViewModel(
    private val bookId: BookId,
    private val storage: EpubStorage,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel(), TextChoices {
    /** How the app makes it: the book comes from the screen, the rest from what Hilt built. */
    @AssistedInject
    constructor(@Assisted bookId: String, container: AppContainer) : this(BookId(bookId), container.epubStorage)

    @AssistedFactory
    interface Factory {
        fun create(bookId: String): EpubReaderViewModel
    }

    private val mutableState = MutableStateFlow<EpubReaderState>(EpubReaderState.Loading)
    val state: StateFlow<EpubReaderState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            mutableState.value = storage.open(bookId)
            launch { followTheSharedTextSetting() }
            storage.bookmarks.of(bookId).collect { marked -> whileReading { it.copy(bookmarks = marked) } }
        }
    }

    /** Marks the place being read, or unmarks it when it already is. */
    fun toggleBookmark() {
        val reading = mutableState.value as? EpubReaderState.Reading ?: return
        val place = reading.place ?: return
        val change = toggleLocation(reading.bookmarks, place, bookId, now())
        viewModelScope.launch { storage.bookmarks.apply(change) }
    }

    fun remove(bookmark: Bookmark) {
        viewModelScope.launch { storage.bookmarks.remove(bookmark) }
    }

    private suspend fun followTheSharedTextSetting() {
        storage.settings.typography().collect { chosen -> whileReading { it.copy(typography = chosen) } }
    }

    /** The reader turned a page or followed a link. */
    fun moved(location: EpubLocation) {
        if (mutableState.value !is EpubReaderState.Reading) return
        whileReading { it.copy(place = location) }
        viewModelScope.launch { storage.places.save(bookId, location) }
    }

    override fun larger() = choose { it.larger() }

    override fun smaller() = choose { it.smaller() }

    override fun use(font: EpubFont) = choose { it.copy(font = font) }

    override fun use(spacing: LineSpacing) = choose { it.copy(lineSpacing = spacing) }

    private fun choose(change: (EpubTypography) -> EpubTypography) {
        val reading = mutableState.value as? EpubReaderState.Reading ?: return
        viewModelScope.launch { storage.settings.save(change(reading.typography)) }
    }

    private fun whileReading(change: (EpubReaderState.Reading) -> EpubReaderState.Reading) {
        mutableState.update { if (it is EpubReaderState.Reading) change(it) else it }
    }
}
