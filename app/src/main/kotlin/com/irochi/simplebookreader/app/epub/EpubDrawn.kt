package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkLaid
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.LocalInkLaid
import com.irochi.simplebookreader.app.annotate.ModeIcon
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.PenHand
import com.irochi.simplebookreader.app.annotate.PointedOut
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.app.reader.Annotating
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * Drawing by hand on an EPUB's pages with the tools a book with pages has: where the strokes are
 * kept, the pens, and how a desk is made for a book whose lines are kept in [AnnotationJournal].
 */
class EpubDrawing(
    val strokes: TiedStrokes,
    val pens: PenSettings,
    val deskFor: (BookId, AnnotationJournal, PenSettings) -> AnnotationDesk,
    /** Draws pen lines with little delay; null draws them the ordinary way. */
    val wetInk: WetInk? = null,
    /** Whether a touch that lands is the hand resting beside a pen in use. */
    val restingHand: (pen: Boolean) -> Boolean = { false },
)

/**
 * What is drawn on the book open on screen: its strokes as they lie on the screen, the desk they
 * are worked on at, and whether the reader is drawing.
 */
@Stable
internal class EpubDrawn(
    val inked: StrokesOnScreen,
    val journal: EpubInkJournal,
    val desk: AnnotationDesk,
    val annotating: Annotating,
    val tools: EpubDrawing,
) {
    /** What drawing takes of the touches on the pages while they are read. */
    val whileRead = TakenWhileRead(this)

    /** The stroke that blinks because the reader chose it in the list of what is drawn in the book. */
    val pointed = PointedOut()

    /** The stroke chosen there, by its name, until the pages have come to it and it blinks. */
    var askedFor: String? by mutableStateOf(null)
}

/**
 * The pens as they draw on an EPUB's screen. A desk takes the screen for the middle of a page
 * three screens wide, and pens are as thick as a share of a page's width: here they are told how
 * much of that width a page of the book takes, so that a pen is as thick as on a page.
 */
internal class ScreenPens(private val kept: PenSettings, private val share: Flow<Float>) : PenSettings {
    override fun pens(): Flow<Pens> = kept.pens().combine(share) { pens, ofThePage -> pens.copy(pageShare = ofThePage) }

    override suspend fun save(pens: Pens) = kept.save(pens.copy(pageShare = 1f))
}

/**
 * How much of the width of the desk's page one page of the book takes on a screen [area] large:
 * a third where the text stands in one column, and a sixth where two stand side by side.
 */
internal fun pageShareOn(area: IntSize): Float = if (area.width > area.height) TWO_COLUMNS else ONE_COLUMN

private const val ONE_COLUMN = 1f / InkScreen.SCREENS
private const val TWO_COLUMNS = ONE_COLUMN / 2

/** Drawing on the book open in [session], once there is one and drawing is offered. */
@Composable
internal fun drawnOn(session: EpubSession?, reading: EpubReaderState.Reading?, drawing: EpubDrawing?): EpubDrawn? =
    if (session == null || reading == null || drawing == null) null else drawnOn(BookDrawnOn(session, reading), drawing)

/** The open book that is drawn on. */
private class BookDrawnOn(val session: EpubSession, val reading: EpubReaderState.Reading)

@Composable
private fun drawnOn(open: BookDrawnOn, drawing: EpubDrawing): EpubDrawn {
    val book = open.reading.book.id
    val on = rememberSaveable(book) { mutableStateOf(false) }
    val share = remember(open.session) { MutableStateFlow(ONE_COLUMN) }
    val drawn = remember(open.session, drawing) { drawnWith(open.session, DeskMade(book, drawing, share), on) }
    KeptInStep(drawn, open.reading, share)
    HandedAnew(drawn)
    return drawn
}

/** What a desk for [book] is made with: where drawing is kept, and how much of its page a page of the book takes. */
private class DeskMade(val book: BookId, val drawing: EpubDrawing, val share: Flow<Float>)

private fun drawnWith(session: EpubSession, made: DeskMade, on: MutableState<Boolean>): EpubDrawn {
    val inked = StrokesOnScreen(session.ink)
    val journal = EpubInkJournal(made.drawing.strokes, session.ink) { inked.now }
    val desk = made.drawing.deskFor(made.book, journal, ScreenPens(made.drawing.pens, made.share))
    return EpubDrawn(inked, journal, desk, Annotating(desk, on), made.drawing)
}

/** Keeps what lies on the screen in step with what is kept, and the journal and the pens with how the pages are. */
@Composable
private fun KeptInStep(drawn: EpubDrawn, reading: EpubReaderState.Reading, share: MutableStateFlow<Float>) {
    val inked = drawn.inked
    val book = reading.book.id
    val kept by remember(drawn, book) { drawn.tools.strokes.of(book) }.collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(inked, kept) {
        inked.kept = kept
        inked.settle()
    }
    SideEffect {
        drawn.journal.setAs = reading.typography
        share.value = pageShareOn(inked.size)
    }
}

/**
 * Hands the desk its page anew whenever the pages show what it does not have: after a turn, when
 * the text is set anew, or when strokes come from elsewhere; not when its own writing comes back.
 */
@Composable
private fun HandedAnew(drawn: EpubDrawn) {
    val now = drawn.inked.now
    LaunchedEffect(drawn, now) { if (!drawn.journal.holds(now)) drawn.desk.pages.laidAnew().join() }
}

/** Begins drawing on the pages, or ends it. */
@Composable
internal fun DrawButton(drawn: EpubDrawn?) {
    val annotating = drawn?.annotating ?: return
    val toggle: () -> Unit = { if (annotating.on) annotating.finish() else annotating.start() }
    IconButton(onClick = toggle, modifier = Modifier.testTag(EpubTags.INK)) { ModeIcon(annotating.on) }
}

/** What the page being drawn on is asked from outside: a turn, and words to be marked. */
internal class DrawnOnAsks(
    val onTurn: (Side) -> Unit,
    val onMarked: (MarkedText) -> Unit,
    /** The marks kept in the book, which change when words just marked have been kept. */
    val marks: Any? = null,
)

/**
 * The screen as the page the reader draws on, with the tools of a book with pages: it shows what
 * the desk has on it and takes the pen. A finger the tools leave alone reads on.
 */
@Composable
internal fun BoxScope.DrawnOnPages(drawn: EpubDrawn, state: DeskState, asks: DrawnOnAsks) {
    val screen = drawn.inked.screen ?: return
    val scope = rememberCoroutineScope()
    val actions = remember(drawn, screen, asks) {
        ScreenInk(drawn.desk, Words(drawn.inked, scope, asks.onMarked), asks.marks)
    }
    val pen = PenHand(state.pens.penOnly, restsAsHand = drawn.tools.restingHand, begun = drawn.whileRead.begun)
    val ink = InkLayer(state, actions, drawn.tools.wetInk, drawn.desk.selecting, drawn.desk.touchUps, pen)
    CompositionLocalProvider(LocalInkLaid provides InkLaid.OVER_A_PAGE_IN_ITS_LOOK) {
        Box(Modifier.matchParentSize().fingerReads(asks.onTurn)) {
            PageInk(InkScreen.PAGE, screen.shown, ink, Modifier.matchParentSize().testTag(EpubTags.INK_AREA))
        }
    }
}
