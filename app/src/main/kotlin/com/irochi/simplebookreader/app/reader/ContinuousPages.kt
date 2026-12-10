package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit

/**
 * The whole book as one column the reader scrolls through, each page as wide as the screen. The
 * page at the top of the screen is the one being read. While a tool is in hand the finger draws,
 * so the column holds still and pages are changed from the toolbar.
 */
@Composable
internal fun ContinuousPages(
    reading: ReaderState.Reading,
    pages: PageSource,
    found: SearchHit<PageIndex>?,
    turning: PageTurning,
    ink: InkLayer,
) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val width = constraints.maxWidth
        val box = PixelSize(width, width * TALLEST)
        // Until a page is drawn it takes the room it will need, so only the pages near the screen
        // are drawn and nothing moves when one appears.
        val cropped = reading.layout.cropMargins
        val shapes by produceState(emptyList<Float>(), pages, cropped) { value = pages.pageShapes(cropped) }
        val density = LocalDensity.current
        val list = rememberLazyListState(initialFirstVisibleItemIndex = reading.page.value)
        FollowScrolling(list, reading.page, turning.onScrolledTo)
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                // While a tool is in hand one finger draws, so the column is scrolled with two.
                .then(
                    if (ink.state.tool == Tool.NONE) {
                        Modifier.taps(turning.onMiddleTap)
                    } else {
                        Modifier.twoFingerScroll(list)
                    },
                )
                .testTag(ReaderTags.PAGE),
            userScrollEnabled = ink.state.tool == Tool.NONE,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GAP.dp),
        ) {
            items(reading.book.pageCount.value, key = { it }) { index ->
                val page = PageIndex(index)
                val request = PageRequest(
                    page = page,
                    cropMargins = reading.layout.cropMargins,
                    zoomScale = 1f,
                    highlight = found?.takeIf { it.target == page }?.range,
                    fileRevision = ink.state.fileRevision,
                )
                val waiting = with(density) { Modifier.height(heightWhileDrawing(shapes, index, width).toDp()) }
                AnnotatedPage(pages, request, PageRoom(box, waiting), ink, ink.state)
            }
        }
    }
}

/**
 * Keeps the column and the page being read in step: scrolling tells [onScrolledTo] which page
 * reached the top, and a page chosen elsewhere (contents, a bookmark, the toolbar) is scrolled to.
 */
@Composable
private fun FollowScrolling(list: LazyListState, page: PageIndex, onScrolledTo: (PageIndex) -> Unit) {
    LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex }.collect { onScrolledTo(PageIndex(it)) } }
    LaunchedEffect(page) { if (list.firstVisibleItemIndex != page.value) list.scrollToItem(page.value) }
}

/**
 * How tall, in pixels, the room kept for a page not yet drawn is: the page's own shape at the
 * screen's [width], never taller than a page is drawn, and the shape of ordinary paper when the
 * book could not tell.
 */
internal fun heightWhileDrawing(shapes: List<Float>, page: Int, width: Int): Int {
    val shape = shapes.getOrNull(page)?.takeIf { it > 0f } ?: USUAL_SHAPE
    return (width * shape.coerceAtMost(TALLEST.toFloat())).toInt()
}

/** No page is drawn taller than this many times the screen's width. */
private const val TALLEST = 2

/** A page of ordinary paper is about this many times as tall as it is wide. */
private const val USUAL_SHAPE = 1.4f
private const val GAP = 8

/** A tap anywhere on the column; scrolling it is not a tap. */
@Composable
private fun Modifier.taps(onTap: () -> Unit): Modifier {
    val current by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures(onTap = { current() }) }
}
