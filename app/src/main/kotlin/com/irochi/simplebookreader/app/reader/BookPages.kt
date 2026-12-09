package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.paper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom
import com.irochi.simplebookreader.domain.reading.ZoomFrame
import com.irochi.simplebookreader.domain.reading.fitWidthZoom
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The page area: one page, or two facing pages meeting in the middle like an open book, which the
 * reader can enlarge, drag and turn. Every new page starts at the fit chosen for the book. The
 * match in [found] is marked on its page.
 */
@Composable
fun BookPages(
    reading: ReaderState.Reading,
    pages: PageSource,
    found: SearchHit<PageIndex>?,
    turning: PageTurning,
    ink: InkLayer,
) {
    if (reading.layout.mode == ViewMode.Continuous) {
        ContinuousPages(reading, pages, found, turning, ink)
    } else {
        TurnedPages(reading, pages, found, turning, ink)
    }
}

@Composable
private fun TurnedPages(
    reading: ReaderState.Reading,
    pages: PageSource,
    found: SearchHit<PageIndex>?,
    turning: PageTurning,
    ink: InkLayer,
) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val layout = reading.layout
        val screen = PixelSize(constraints.maxWidth, constraints.maxHeight)
        var content by remember { mutableStateOf(PixelSize(0, 0)) }
        val frame = ZoomFrame(content, screen)
        var zoom by remember(reading.page, layout, frame) {
            mutableStateOf(if (layout.fit == PageFit.WIDTH) fitWidthZoom(frame) else Zoom.NONE)
        }
        // Pages are redrawn finer only once the fingers have settled on a size.
        val settledScale by produceState(Zoom.MIN_SCALE, zoom.scale) {
            delay(SETTLE_MILLIS)
            value = zoom.scale
        }
        val gestures = object : ReaderGestureHandler {
            override fun transform(pinch: Pinch) {
                zoom = zoom.changedBy(pinch, frame)
            }

            override fun turnToward(side: Side) =
                if (side == layout.direction.forwardSide) turning.onNext() else turning.onPrevious()

            override fun pageIsWiderThanScreen() = zoom.overflowsSideways(frame)
        }
        val shown = layout.direction.leftToRight(reading.visible)
        val pageBox = PixelSize(screen.width / shown.size, screen.height)
        val percent = stringResource(R.string.reader_zoom_percent, (zoom.scale * PERCENT).roundToInt())
        Box(
            modifier = Modifier
                .fillMaxSize()
                // While a tool is in hand one finger draws, so the page is moved with two.
                .then(
                    if (ink.state.tool == Tool.NONE) {
                        Modifier.readerGestures(gestures)
                    } else {
                        Modifier.twoFingerGestures(gestures)
                    },
                )
                .semantics { stateDescription = percent }
                .testTag(ReaderTags.PAGE),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .wrapContentSize(unbounded = true)
                    .onSizeChanged { content = PixelSize(it.width, it.height) }
                    .graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.panX
                        translationY = zoom.panY
                    },
            ) {
                shown.forEach { page ->
                    val request = PageRequest(
                        page = page,
                        cropMargins = layout.cropMargins,
                        zoomScale = settledScale,
                        highlight = found?.takeIf { it.target == page }?.range,
                        fileRevision = ink.state.fileRevision,
                    )
                    AnnotatedPage(pages, request, PageRoom(pageBox), ink)
                }
            }
        }
    }
}

/** One page's picture with the unsaved annotations and the reader's finger on top of it. */
@Composable
internal fun AnnotatedPage(pages: PageSource, request: PageRequest, room: PageRoom, ink: InkLayer) {
    val part by produceState(ContentBounds.WHOLE_PAGE, pages, request.page, request.cropMargins) {
        value = pages.partShown(request.page, request.cropMargins)
    }
    Box(Modifier.testTag(ReaderTags.pageImage(request.page)).paper(LocalPaper.current)) {
        PageImage(pages, request, room)
        PageInk(request.page, part, ink, Modifier.matchParentSize())
    }
}

/** What turning the page forward and back does, and what scrolling to a page does. */
class PageTurning(val onPrevious: () -> Unit, val onNext: () -> Unit, val onScrolledTo: (PageIndex) -> Unit = {})

private const val SETTLE_MILLIS = 200L
private const val PERCENT = 100
