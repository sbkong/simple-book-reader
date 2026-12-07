package com.simplebookreader.app.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplebookreader.app.R
import com.simplebookreader.app.common.BookBar
import com.simplebookreader.app.common.BookPanel
import com.simplebookreader.app.common.BookScaffold
import com.simplebookreader.app.common.BookmarkList
import com.simplebookreader.app.common.ContentsList
import com.simplebookreader.app.common.PlaceLabel
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.reading.BookmarkPlace
import com.simplebookreader.domain.reading.TocEntry
import com.simplebookreader.domain.reading.entryBeingRead

@Composable
fun ReaderScreen(viewModel: ReaderViewModel, openPages: (Book) -> PageSource, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reading = state as? ReaderState.Reading
    val pages = reading?.let { openedPages(it.book, openPages) }
    BookScaffold(
        bar = BookBar(reading?.book?.title.orEmpty(), onClose, reading?.bookmarked, viewModel::toggleBookmark),
        panel = { close -> if (reading != null && pages != null) Panel(reading, pages, viewModel, close) },
        options = { if (reading != null) ViewOptionsMenu(reading.layout, viewModel) },
    ) {
        when {
            state == ReaderState.Missing -> Text(stringResource(R.string.reader_missing))
            reading != null && pages != null -> Box(Modifier.fillMaxSize()) {
                BookPages(reading, pages, viewModel::previous, viewModel::next)
                PlaceLabel(pagesOf(reading), ReaderTags.PAGE_INDICATOR)
            }
        }
    }
}

/** The book's pages, opened once for as long as the book is on screen. */
@Composable
private fun openedPages(book: Book, openPages: (Book) -> PageSource): PageSource {
    val pages = remember(book.id) { openPages(book) }
    DisposableEffect(pages) { onDispose { pages.close() } }
    return pages
}

@Composable
private fun Panel(reading: ReaderState.Reading, pages: PageSource, viewModel: ReaderViewModel, close: () -> Unit) {
    val goTo: (PageIndex) -> Unit = { page ->
        viewModel.goTo(page)
        close()
    }
    BookPanel(
        contents = {
            val entries by produceState(emptyList<TocEntry<PageIndex>>(), pages) { value = pages.outline() }
            ContentsList(entries, entryBeingRead(entries, reading.visible.last()), goTo)
        },
        bookmarks = {
            BookmarkList(
                bookmarks = reading.bookmarks,
                onPick = { bookmark -> (bookmark.place as? BookmarkPlace.Page)?.let { goTo(it.page) } },
                onRemove = viewModel::remove,
            )
        },
    )
}

@Composable
private fun pagesOf(reading: ReaderState.Reading): String {
    val shown = reading.visible
    val total = reading.book.pageCount.value
    return if (shown.size == 1) {
        stringResource(R.string.reader_page_of, shown.first().pageNumber, total)
    } else {
        stringResource(R.string.reader_pages_of, shown.first().pageNumber, shown.last().pageNumber, total)
    }
}
