package com.simplebookreader.app.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplebookreader.app.R
import com.simplebookreader.app.common.BookScaffold
import com.simplebookreader.app.common.PlaceLabel
import com.simplebookreader.domain.library.Book

@Composable
fun ReaderScreen(viewModel: ReaderViewModel, openPages: (Book) -> PageSource, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reading = state as? ReaderState.Reading
    BookScaffold(
        title = reading?.book?.title.orEmpty(),
        onClose = onClose,
        options = { if (reading != null) ViewOptionsMenu(reading.layout, viewModel) },
    ) {
        when (val current = state) {
            ReaderState.Loading -> Unit
            ReaderState.Missing -> Text(stringResource(R.string.reader_missing))
            is ReaderState.Reading -> Pages(current, openPages, viewModel::previous, viewModel::next)
        }
    }
}

@Composable
private fun Pages(
    reading: ReaderState.Reading,
    openPages: (Book) -> PageSource,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val book = reading.book
    val pages = remember(book.id) { openPages(book) }
    DisposableEffect(pages) { onDispose { pages.close() } }
    Box(Modifier.fillMaxSize()) {
        BookPages(reading, pages, onPrevious, onNext)
        PlaceLabel(pagesOf(reading), ReaderTags.PAGE_INDICATOR)
    }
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
