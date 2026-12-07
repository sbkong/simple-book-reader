package com.simplebookreader.app.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplebookreader.app.R
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.reading.Side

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
    val forwardSide = reading.layout.direction.forwardSide
    Box(Modifier.fillMaxSize().turnPages(forwardSide, onPrevious, onNext).testTag(ReaderTags.PAGE)) {
        FacingPages(pages, reading.layout.direction.leftToRight(reading.visible), reading.layout.cropMargins)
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

/** One page fills the screen; two pages sit side by side and meet in the middle like an open book. */
@Composable
private fun FacingPages(pages: PageSource, leftToRight: List<PageIndex>, cropMargins: Boolean) {
    Row(Modifier.fillMaxSize()) {
        leftToRight.forEachIndexed { position, page ->
            val towardSpine = when {
                leftToRight.size == 1 -> Alignment.Center
                position == 0 -> Alignment.CenterEnd
                else -> Alignment.CenterStart
            }
            PageImage(
                pages = pages,
                page = page,
                cropMargins = cropMargins,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag(ReaderTags.pageImage(page)),
                alignment = towardSpine,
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

/**
 * Tap the side the book continues on, or swipe away from it, to go forward; the other way goes back.
 * The middle third is left for other gestures.
 */
private fun Modifier.turnPages(forwardSide: Side, onPrevious: () -> Unit, onNext: () -> Unit): Modifier {
    val onLeft = if (forwardSide == Side.LEFT) onNext else onPrevious
    val onRight = if (forwardSide == Side.RIGHT) onNext else onPrevious
    return pointerInput(onLeft, onRight) {
        detectTapGestures { position ->
            when {
                position.x < size.width / EDGE_FRACTION -> onLeft()
                position.x > size.width - size.width / EDGE_FRACTION -> onRight()
            }
        }
    }.pointerInput(onLeft, onRight) {
        var dragged = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragged = 0f },
            onHorizontalDrag = { _, amount -> dragged += amount },
            onDragEnd = {
                // Dragging the page to the left pulls in what lies to the right, and the reverse.
                when {
                    dragged < -SWIPE_THRESHOLD_PX -> onRight()
                    dragged > SWIPE_THRESHOLD_PX -> onLeft()
                }
            },
        )
    }
}

private const val EDGE_FRACTION = 3
private const val SWIPE_THRESHOLD_PX = 80f
