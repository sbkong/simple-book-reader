package com.irochi.simplebookreader.app.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.LayoutDefault
import com.irochi.simplebookreader.domain.reading.NoLayoutDefault
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ReadingLayouts
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.anchorOf
import com.irochi.simplebookreader.domain.reading.apply
import com.irochi.simplebookreader.domain.reading.bookmarksOn
import com.irochi.simplebookreader.domain.reading.nextAnchor
import com.irochi.simplebookreader.domain.reading.previousAnchor
import com.irochi.simplebookreader.domain.reading.startingPage
import com.irochi.simplebookreader.domain.reading.togglePages
import com.irochi.simplebookreader.domain.reading.visiblePages
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface ReaderState {
    data object Loading : ReaderState

    data object Missing : ReaderState

    /** [page] is the first page on screen; [visible] is everything on screen, in reading order. */
    data class Reading(
        val book: Book,
        val page: PageIndex,
        val layout: ReadingLayout,
        val bookmarks: List<Bookmark>,
        /** Goes up each time the book's file is changed, so that it is opened anew. */
        val revision: Int = 0,
    ) : ReaderState {
        val visible: List<PageIndex> get() = visiblePages(page, book.pageCount, layout.mode)

        /** True when any page on screen has a bookmark. */
        val bookmarked: Boolean get() = bookmarksOn(bookmarks, visible).isNotEmpty()
    }
}

/** Everything a paged book keeps on the device. */
class ReaderStorage(
    val library: Library,
    val positions: ReadingPositions,
    val layouts: ReadingLayouts,
    val bookmarks: Bookmarks,
    /** What a book is laid out as when neither it nor the reader says; it depends on the screen. */
    val startingLayout: ReadingLayout = ReadingLayout.DEFAULT,
    /** The layout the reader chose for books that have none of their own. */
    val defaults: LayoutDefault = NoLayoutDefault,
) {
    /**
     * The book as it was left: its layout and the page it was on, shown in that layout. A book
     * whose layout was never changed has none of its own, and takes the one chosen for all books.
     */
    suspend fun open(book: Book): ReaderState.Reading {
        val layout = layouts.layoutOf(book.id) ?: defaults.layout().first() ?: startingLayout
        val page = anchorOf(startingPage(positions.pageOf(book.id), book.pageCount), book.pageCount, layout.mode)
        return ReaderState.Reading(book, page, layout, bookmarks = emptyList())
    }
}

/** Where paged books keep their place, layout and bookmarks, before it is known how a new book starts. */
class ReaderKept @Inject constructor(
    private val library: Library,
    private val positions: ReadingPositions,
    private val layouts: ReadingLayouts,
    private val bookmarks: Bookmarks,
    private val defaults: LayoutDefault,
) {
    /** [startingLayout] is what a book is laid out as when nothing was chosen; it depends on the screen. */
    fun storageStartingWith(startingLayout: ReadingLayout) =
        ReaderStorage(library, positions, layouts, bookmarks, startingLayout, defaults)
}

@HiltViewModel(assistedFactory = ReaderViewModel.Factory::class)
class ReaderViewModel(
    private val bookId: BookId,
    private val storage: ReaderStorage,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel(), ViewChoices {
    /** How the app makes it: the book and the layout for a book never opened come from the screen. */
    @AssistedInject
    constructor(@Assisted bookId: String, @Assisted startingLayout: ReadingLayout, kept: ReaderKept) :
        this(BookId(bookId), kept.storageStartingWith(startingLayout))

    @AssistedFactory
    interface Factory {
        fun create(bookId: String, startingLayout: ReadingLayout): ReaderViewModel
    }

    private val mutableState = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val book = storage.library.find(bookId)
            mutableState.value = if (book == null) ReaderState.Missing else storage.open(book)
            storage.bookmarks.of(bookId).collect { marked -> change { it.copy(bookmarks = marked) } }
        }
    }

    /** Marks what is on screen, or unmarks it when it already is. */
    fun toggleBookmark() {
        val reading = mutableState.value as? ReaderState.Reading ?: return
        val change = togglePages(reading.bookmarks, reading.visible, bookId, now())
        viewModelScope.launch { storage.bookmarks.apply(change) }
    }

    fun remove(bookmark: Bookmark) {
        viewModelScope.launch { storage.bookmarks.remove(bookmark) }
    }

    fun next() = change { it.copy(page = nextAnchor(it.page, it.book.pageCount, it.layout.mode)) }

    fun previous() = change { it.copy(page = previousAnchor(it.page, it.book.pageCount, it.layout.mode)) }

    /** Jumps to the view that shows [page]. */
    fun goTo(page: PageIndex) = change { it.copy(page = anchorOf(page, it.book.pageCount, it.layout.mode)) }

    /**
     * The book's pages were changed in its file: [after] is the book as it is now. The file is
     * opened anew and the view that shows [show] is on screen.
     */
    fun pagesChanged(after: Book, show: PageIndex) = change { reading ->
        val page = anchorOf(show, after.pageCount, reading.layout.mode)
        reading.copy(book = after, page = page, revision = reading.revision + 1)
    }

    /** Changes how many pages are on screen, keeping the page being read visible. */
    override fun show(mode: ViewMode) = change { reading ->
        reading.copy(
            layout = reading.layout.copy(mode = mode),
            page = anchorOf(reading.page, reading.book.pageCount, mode),
        )
    }

    override fun arrange(change: (ReadingLayout) -> ReadingLayout) = change { it.copy(layout = change(it.layout)) }

    /** Applies a change to what is being read and remembers whatever part of it changed. */
    private fun change(transform: (ReaderState.Reading) -> ReaderState.Reading) {
        val before = mutableState.value as? ReaderState.Reading ?: return
        val after = transform(before)
        mutableState.value = after
        viewModelScope.launch {
            if (after.page != before.page) storage.positions.save(bookId, after.page)
            if (after.layout != before.layout) storage.layouts.save(bookId, after.layout)
        }
    }
}
