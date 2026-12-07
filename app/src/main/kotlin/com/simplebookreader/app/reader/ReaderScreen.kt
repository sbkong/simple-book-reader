package com.simplebookreader.app.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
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
    BackHandler(onBack = onClose)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = (state as? ReaderState.Reading)?.book?.title.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.reader_back))
                    }
                },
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
    Box(Modifier.fillMaxSize().turnPages(onPrevious, onNext).testTag(ReaderTags.PAGE)) {
        PageImage(pages, reading.page, Modifier.fillMaxSize())
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            shape = MaterialTheme.shapes.small,
            tonalElevation = 4.dp,
        ) {
            Text(
                text = stringResource(R.string.reader_page_of, reading.page.pageNumber, book.pageCount.value),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag(ReaderTags.PAGE_INDICATOR),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Tap the left or right third, or swipe sideways, to turn the page like a book. */
private fun Modifier.turnPages(onPrevious: () -> Unit, onNext: () -> Unit): Modifier =
    pointerInput(onPrevious, onNext) {
        detectTapGestures { position ->
            when {
                position.x < size.width / EDGE_FRACTION -> onPrevious()
                position.x > size.width - size.width / EDGE_FRACTION -> onNext()
            }
        }
    }.pointerInput(onPrevious, onNext) {
        var dragged = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragged = 0f },
            onHorizontalDrag = { _, amount -> dragged += amount },
            onDragEnd = {
                when {
                    dragged < -SWIPE_THRESHOLD_PX -> onNext()
                    dragged > SWIPE_THRESHOLD_PX -> onPrevious()
                }
            },
        )
    }

private const val EDGE_FRACTION = 3
private const val SWIPE_THRESHOLD_PX = 80f
