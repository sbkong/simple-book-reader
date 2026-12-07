package com.simplebookreader.app.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplebookreader.app.R
import com.simplebookreader.domain.library.Book

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(viewModel: ReaderViewModel, openPages: (Book) -> PageSource, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reading = state as? ReaderState.Reading
    BackHandler(onBack = onClose)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(reading?.book?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.reader_back))
                    }
                },
                actions = { if (reading != null) ViewOptionsMenu(reading.layout, viewModel) },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            when (val current = state) {
                ReaderState.Loading -> Unit
                ReaderState.Missing -> Text(stringResource(R.string.reader_missing))
                is ReaderState.Reading -> Pages(current, openPages, viewModel::previous, viewModel::next)
            }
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
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            shape = MaterialTheme.shapes.small,
            tonalElevation = 4.dp,
        ) {
            Text(
                text = pagesOf(reading),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag(ReaderTags.PAGE_INDICATOR),
                style = MaterialTheme.typography.labelLarge,
            )
        }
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
