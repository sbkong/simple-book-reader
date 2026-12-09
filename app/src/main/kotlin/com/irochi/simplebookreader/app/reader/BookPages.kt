package com.irochi.simplebookreader.app.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.paper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom
import com.irochi.simplebookreader.domain.reading.ZoomFrame
import com.irochi.simplebookreader.domain.reading.sideEnteredFrom
import com.irochi.simplebookreader.domain.reading.visiblePages
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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
        // Locking or unlocking leaves the page as it is; the lock shows on the next page that comes up.
        var zoom by remember(reading.page, layout.copy(lockedZoom = null), frame) {
            mutableStateOf(layout.zoomOn(frame))
        }
        val locked = layout.lockedZoom != null
        SideEffect { turning.seen.zoom = zoom }
        // Pages are redrawn finer only once the fingers have settled on a size.
        val settledScale by produceState(Zoom.MIN_SCALE, zoom.scale) {
            delay(SETTLE_MILLIS)
            value = zoom.scale
        }
        val gestures = object : ReaderGestureHandler {
            /** A locked page stays put: fingers then only turn it. */
            override fun transform(pinch: Pinch) {
                if (!locked) zoom = zoom.changedBy(pinch, frame)
            }

            override fun turnToward(side: Side) =
                if (side == layout.direction.forwardSide) turning.onNext() else turning.onPrevious()

            override fun pageIsWiderThanScreen() = !locked && zoom.overflowsSideways(frame)

            override fun tappedMiddle() = turning.onMiddleTap()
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
            Box(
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
                PagesInTurn(reading) { visible ->
                    Row {
                        layout.direction.leftToRight(visible).forEach { page ->
                            val marked = found?.takeIf { it.target == page }?.range
                            val request =
                                PageRequest(page, layout.cropMargins, settledScale, marked, ink.state.fileRevision)
                            AnnotatedPage(pages, request, PageRoom(pageBox), ink)
                        }
                    }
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

/**
 * Shows the pages on screen through [content]. When the reader chose an effect, the pages of the
 * view being left give way to the new ones with it; otherwise they simply change.
 */
@Composable
private fun PagesInTurn(reading: ReaderState.Reading, content: @Composable (List<PageIndex>) -> Unit) {
    val effect = LocalTurnChoice.current?.effect ?: TurnEffect.NONE
    if (effect == TurnEffect.NONE) {
        content(reading.visible)
        return
    }
    val book = reading.book
    val layout = reading.layout
    AnimatedContent(
        targetState = reading.page,
        transitionSpec = { turnWith(effect, sideEnteredFrom(initialState, targetState, layout.direction)) },
        label = "page turn",
    ) { page ->
        content(visiblePages(page, book.pageCount, layout.mode))
    }
}

/** How the pages change places: sliding in from [from], or fading. Their room changes at once. */
internal fun turnWith(effect: TurnEffect, from: Side): ContentTransform {
    val toward = if (from == Side.RIGHT) 1 else -1
    val room = SizeTransform(clip = false) { _, _ -> snap() }
    return if (effect == TurnEffect.SLIDE) {
        val incoming = slideInHorizontally { it * toward }
        ContentTransform(incoming, slideOutHorizontally { -it * toward }, sizeTransform = room)
    } else {
        ContentTransform(fadeIn(), fadeOut(), sizeTransform = room)
    }
}

/**
 * What turning the page forward and back does, what scrolling to a page does, and what a tap in
 * the middle of the page does.
 */
class PageTurning(
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onScrolledTo: (PageIndex) -> Unit = {},
    val onMiddleTap: () -> Unit = {},
    /** Where the pages note how they are enlarged just now, for whoever wants to lock that. */
    val seen: ZoomSeen = ZoomSeen(),
)

/** How the page on screen is enlarged and placed at this moment. */
class ZoomSeen {
    var zoom: Zoom = Zoom.NONE
}

private const val SETTLE_MILLIS = 200L
private const val PERCENT = 100
