package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.Zoom
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import com.irochi.simplebookreader.domain.reading.SearchHit

/**
 * The whole book as one column the reader scrolls through. Fitted to the width each page is as
 * wide as the screen; fitted whole, each is as large as still shows all of it at once. The page at
 * the top of the screen is the one being read. While a tool is in hand and a finger draws, the
 * column holds still under one finger and is moved with two; where only the pen draws, a finger
 * scrolls it as when reading, with a tool in hand or not.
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
        val box = roomFor(reading.layout.fit, PixelSize(constraints.maxWidth, constraints.maxHeight))
        // Until a page is drawn it takes the room it will need, so only the pages near the screen
        // are drawn and nothing moves when one appears.
        val cropped = reading.layout.cropMargins
        val shapes by produceState(emptyList<Float>(), pages, cropped) { value = pages.pageShapes(cropped) }
        val density = LocalDensity.current
        val list = rememberLazyListState(initialFirstVisibleItemIndex = reading.page.value)
        FollowScrolling(list, reading.page, turning.onScrolledTo)
        val enlarged = remember { ColumnZoom() }
        val zoom = enlarged.zoom
        // Pages are redrawn finer only once the fingers have settled on a size.
        val settledScale by produceState(Zoom.MIN_SCALE, zoom.scale) {
            delay(SETTLE_MILLIS)
            value = zoom.scale
        }
        val percent = stringResource(R.string.reader_zoom_percent, (zoom.scale * PERCENT).roundToInt())
        // What fingers do is the reader's one choice, as in every other view: they read on unless they draw.
        val fingersRead = ink.state.tool == Tool.NONE || ink.pen.writesAlone
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                .keepingOff(penOn(ink) == PenOnPage.RESTS)
                // Two fingers enlarge and move the column. While one finger draws, they are also
                // the only way to scroll it.
                .twoFingerColumn(list, enlarged)
                .then(if (fingersRead) Modifier.oneFinger(enlarged, turning.onMiddleTap) else Modifier)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(HALF, 0f)
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.panX
                }
                .semantics { stateDescription = percent }
                .testTag(ReaderTags.PAGE),
            userScrollEnabled = fingersRead,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GAP.dp),
        ) {
            items(reading.book.pageCount.value, key = { it }) { index ->
                val page = PageIndex(index)
                val request = PageRequest(
                    page = page,
                    cropMargins = reading.layout.cropMargins,
                    zoomScale = settledScale,
                    highlight = found?.takeIf { it.target == page }?.range,
                    fileRevision = ink.state.fileRevision,
                )
                val waiting = with(density) { Modifier.height(heightWhileDrawing(shapes, index, box).toDp()) }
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
 * The room one page of the column may take on [screen]: fitted to the width it is as wide as the
 * screen and as tall as it then comes, up to a limit; fitted whole it stays within the screen.
 */
internal fun roomFor(fit: PageFit, screen: PixelSize): PixelSize =
    if (fit == PageFit.WIDTH) PixelSize(screen.width, screen.width * TALLEST) else screen

/**
 * How tall, in pixels, the room kept for a page not yet drawn is: the page's own shape fitted
 * into the room [box] gives it, as wide as that allows and never taller, and the shape of
 * ordinary paper when the book could not tell.
 */
internal fun heightWhileDrawing(shapes: List<Float>, page: Int, box: PixelSize): Int {
    val shape = shapes.getOrNull(page)?.takeIf { it > 0f } ?: USUAL_SHAPE
    return minOf((box.width * shape).toInt(), box.height)
}

/** No page is drawn taller than this many times the screen's width. */
private const val TALLEST = 2

/** A page of ordinary paper is about this many times as tall as it is wide. */
private const val USUAL_SHAPE = 1.4f
private const val GAP = 8

/**
 * What one finger does to the column beyond scrolling it: a tap anywhere is told to [onTap], and
 * a drag sideways moves the column while it is enlarged.
 */
@Composable
private fun Modifier.oneFinger(enlarged: ColumnZoom, onTap: () -> Unit): Modifier {
    val current by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures(onTap = { current() }) }
        .pointerInput(enlarged) {
            detectHorizontalDragGestures { _, dragged -> enlarged.dragged(dragged, size) }
        }
}

private const val SETTLE_MILLIS = 200L
private const val PERCENT = 100
private const val HALF = 0.5f

/**
 * Takes every touch of a pen before anything in the column sees it, while the pen is [kept] for
 * writing: it then scrolls nothing and taps nothing.
 */
private fun Modifier.keepingOff(kept: Boolean): Modifier = if (!kept) {
    this
} else {
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes
                    .filter { it.type == PointerType.Stylus || it.type == PointerType.Eraser }
                    .forEach { it.consume() }
            }
        }
    }
}
