package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.PointedOutOn
import com.irochi.simplebookreader.app.annotate.StillInk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.paper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom
import com.irochi.simplebookreader.domain.reading.ZoomFrame
import com.irochi.simplebookreader.domain.reading.sideOfTurn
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
    val layout = reading.layout
    val scene = sceneOf(reading)
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val screen = PixelSize(constraints.maxWidth, constraints.maxHeight)
        var content by remember { mutableStateOf(PixelSize(0, 0)) }
        val frame = ZoomFrame(content, screen)
        // Locking or unlocking leaves the page as it is; the lock shows on the next page that comes up.
        val zoomed = remember(reading.page, layout.copy(lockedZoom = null), frame) {
            mutableStateOf(layout.zoomOn(frame))
        }
        val zoom by zoomed
        SideEffect { turning.seen.zoom = zoom }
        // Pages are redrawn finer only once the fingers have settled on a size.
        val settledScale by produceState(Zoom.MIN_SCALE, zoom.scale) {
            delay(SETTLE_MILLIS)
            value = zoom.scale
        }
        val gestures = TurnedHands(Zoomed(zoomed, frame, layout), turning, scene, penOn(ink))
        val percent = stringResource(R.string.reader_zoom_percent, (zoom.scale * PERCENT).roundToInt())
        Box(
            modifier = Modifier
                .fillMaxSize()
                // While a tool is in hand one finger draws, so the page is moved with two; unless only the
                // pen draws because annotating began with it, and fingers are left to read with.
                .then(
                    if (ink.state.tool == Tool.NONE || ink.pen.writesAlone) {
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
                PagesInTurn(scene, screen.width) { page, view ->
                    val read = view === scene.base
                    val marked = found?.takeIf { it.target == page }?.range
                    // A page waiting beside the one being read is drawn as large as it will first be shown.
                    val scale = if (read) settledScale else layout.zoomOn(frame).scale
                    val request = PageRequest(page, layout.cropMargins, scale, marked, ink.state.fileRevision)
                    val box = PixelSize(screen.width / view.pages.size, screen.height)
                    AnnotatedPage(pages, request, PageRoom(box), ink.takeIf { read }, ink.state)
                }
            }
        }
    }
}

/**
 * The views on screen for what is being read, and the turn they are part of. When the page being
 * read changes to one a turn away, the pages turn there with the effect the reader chose.
 */
@Composable
private fun sceneOf(reading: ReaderState.Reading): TurnScene {
    val scope = rememberCoroutineScope()
    val layout = reading.layout
    val effect = LocalTurnChoice.current?.effect ?: TurnEffect.NONE
    val turn = remember(layout.mode, layout.direction) { PageTurn(reading.page, scope) }
    LaunchedEffect(turn, reading.page) {
        val count = reading.book.pageCount
        turn.goTo(reading.page) { from, to ->
            sideOfTurn(from, to, count, layout).takeIf { effect != TurnEffect.NONE }
        }
    }
    return TurnScene(turn, viewsAround(turn, reading, effect), effect, layout.direction.forwardSide)
}

/** What a pen on the page is for, as the ink layer has it. */
internal fun penOn(ink: InkLayer): PenOnPage = when {
    ink.pen.writesAlone -> PenOnPage.WRITES
    ink.pen.onBegin != null && ink.state.tool == Tool.NONE && ink.state.pens.penStarts -> PenOnPage.BEGINS
    // Only on a page being read: with a tool in hand the pen is what works the tool.
    ink.state.tool == Tool.NONE && !ink.state.pens.penTurns -> PenOnPage.RESTS
    else -> PenOnPage.TURNS
}

/** How the pages are enlarged just now, on what, and how the book is laid out. */
private class Zoomed(val zoom: MutableState<Zoom>, val frame: ZoomFrame, val layout: ReadingLayout) {
    /** A locked page stays put: fingers then only turn it. */
    val locked: Boolean get() = layout.lockedZoom != null
}

/** What fingers on pages that are turned do to them. */
private class TurnedHands(
    private val zoomed: Zoomed,
    private val turning: PageTurning,
    private val scene: TurnScene,
    private val pen: PenOnPage,
) : ReaderGestureHandler {
    override fun pen() = pen

    override fun transform(pinch: Pinch) {
        if (!zoomed.locked) zoomed.zoom.value = zoomed.zoom.value.changedBy(pinch, zoomed.frame)
    }

    override fun turnToward(side: Side) =
        if (side == zoomed.layout.direction.forwardSide) turning.onNext() else turning.onPrevious()

    override fun pageIsWiderThanScreen() = !zoomed.locked && zoomed.zoom.value.overflowsSideways(zoomed.frame)

    override fun tappedMiddle() = turning.onMiddleTap()

    /**
     * Dragging the pages to the left pulls in what lies to the right. A finger that crosses the
     * pages turns them all the way, so the lifted edge keeps up with it; where they go on a page
     * at a time, crossing one page does, so the page that moves over keeps up with it.
     */
    override fun pulled(dragged: Float) {
        val pagesMoved = if (zoomed.layout.mode == ViewMode.SlidingSpread) ONE_OF_TWO else 1f
        scene.turn.pull(-dragged / (zoomed.frame.content.width * pagesMoved).coerceAtLeast(1f), scene.sides)
    }

    override fun letGo() = scene.turn.letGo()
}

/**
 * The page and what is drawn on it are kept as one picture while the page is not enlarged, so that
 * beginning or ending a turn does not draw every line again. An enlarged page is drawn as it is,
 * which stays sharp however much it is enlarged.
 */
private fun Modifier.keptAsOnePicture(kept: Boolean): Modifier = graphicsLayer {
    compositingStrategy = if (kept) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}

/**
 * One page's picture with the unsaved annotations on top of it. With [ink] it is the page being
 * read and takes the reader's finger and pen; without, it is a page on its way in or out, which
 * only shows what is on it.
 */
@Composable
internal fun AnnotatedPage(pages: PageSource, request: PageRequest, room: PageRoom, ink: InkLayer?, state: DeskState) {
    val part by produceState(ContentBounds.WHOLE_PAGE, pages, request.page, request.cropMargins) {
        value = pages.partShown(request.page, request.cropMargins)
    }
    val tag = if (ink != null) ReaderTags.pageImage(request.page) else ReaderTags.pageBeside(request.page)
    Box {
        Box(Modifier.testTag(tag).paper(LocalPaper.current)) {
            PageAsDrawnOn(pages, request, room, Drawn(part, state))
            // What takes the finger and the pen lies over that picture, not in it: a line is drawn under
            // the pen at once.
            if (ink != null) PageInk(request.page, part, ink, Modifier.matchParentSize(), dry = false)
        }
        // Not of the paper: the mark around what the reader asked to be shown is as plain on dark
        // paper as on light.
        PointedOutOn(request.page, part, Modifier.matchParentSize())
    }
}

/** What has been drawn on a page: the part of the page its picture shows, and the annotations. */
private class Drawn(val part: ContentBounds, val state: DeskState)

/** The page's picture and what has been drawn on it, kept together as one picture while the page is not enlarged. */
@Composable
private fun PageAsDrawnOn(pages: PageSource, request: PageRequest, room: PageRoom, drawn: Drawn) {
    val enlarged = request.zoomScale > 1f
    Box(Modifier.keptAsOnePicture(!enlarged)) {
        PageImage(pages, request, room)
        StillInk(request.page, drawn.part, drawn.state, Modifier.matchParentSize(), enlarged)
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
private const val ONE_OF_TWO = 0.5f
private const val PERCENT = 100
