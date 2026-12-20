package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLaid
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.LocalInkLaid
import com.irochi.simplebookreader.app.annotate.ModeIcon
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.PenHand
import com.irochi.simplebookreader.app.annotate.ToolbarActions
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.app.reader.Annotating
import com.irochi.simplebookreader.app.reader.Clear
import com.irochi.simplebookreader.app.reader.PagesWithTools
import com.irochi.simplebookreader.app.reader.Tooled
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.other
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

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
)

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

/**
 * Drawing on the book open in [session], once there is one and drawing is offered. The desk is
 * handed its page anew whenever the pages show what it does not have: after a turn, when the
 * text is set anew, or when strokes come from elsewhere; not when its own writing comes back.
 */
@Composable
internal fun drawnOn(session: EpubSession?, reading: EpubReaderState.Reading?, drawing: EpubDrawing?): EpubDrawn? {
    if (session == null || reading == null || drawing == null) return null
    val book = reading.book.id
    val on = rememberSaveable(book) { mutableStateOf(false) }
    val share = remember(session) { MutableStateFlow(ONE_COLUMN) }
    val drawn = remember(session, drawing) {
        val inked = StrokesOnScreen(session.ink)
        val journal = EpubInkJournal(drawing.strokes, session.ink) { inked.now }
        val desk = drawing.deskFor(book, journal, ScreenPens(drawing.pens, share))
        EpubDrawn(inked, journal, desk, Annotating(desk, on), drawing)
    }
    val kept by remember(drawing, book) { drawing.strokes.of(book) }.collectAsStateWithLifecycle(emptyList())
    val inked = drawn.inked
    LaunchedEffect(inked, kept) {
        inked.kept = kept
        inked.settle()
    }
    SideEffect {
        drawn.journal.setAs = reading.typography
        share.value = pageShareOn(inked.size)
    }
    val now = inked.now
    LaunchedEffect(drawn, now) { if (!drawn.journal.holds(now)) drawn.desk.pages.laidAnew().join() }
    return drawn
}

/** Begins drawing on the pages, or ends it. */
@Composable
internal fun DrawButton(annotating: Annotating) {
    val toggle: () -> Unit = { if (annotating.on) annotating.finish() else annotating.start() }
    IconButton(onClick = toggle, modifier = Modifier.testTag(EpubTags.INK)) { ModeIcon(annotating.on) }
}

/** What the page being drawn on is asked from outside: a turn, and words to be marked. */
internal class DrawnOnAsks(val onTurn: (Side) -> Unit, val onMarked: (WordsOnScreen) -> Unit)

/**
 * The screen as the page the reader draws on, with the tools of a book with pages: it shows what
 * the desk has on it and takes the pen. A finger the tools leave alone reads on.
 */
@Composable
internal fun BoxScope.DrawnOnPages(drawn: EpubDrawn, state: DeskState, asks: DrawnOnAsks) {
    val screen = drawn.inked.screen ?: return
    val scope = rememberCoroutineScope()
    val actions = remember(drawn, screen, asks) { ScreenInk(drawn.desk, Words(drawn.inked, scope, asks.onMarked)) }
    val pen = PenHand(state.pens.penOnly, restsAsHand = drawn.tools.restingHand)
    val ink = InkLayer(state, actions, drawn.tools.wetInk, drawn.desk.selecting, drawn.desk.touchUps, pen)
    CompositionLocalProvider(LocalInkLaid provides InkLaid.OVER_A_PAGE_IN_ITS_LOOK) {
        Box(Modifier.matchParentSize().fingerReads(asks.onTurn)) {
            PageInk(InkScreen.PAGE, screen.shown, ink, Modifier.matchParentSize().testTag(EpubTags.INK_AREA))
        }
    }
}

/** The words of the text under a line drawn on the screen, and what is done with them once they are marked. */
private class Words(
    private val inked: StrokesOnScreen,
    private val scope: CoroutineScope,
    private val onMarked: (WordsOnScreen) -> Unit,
) {
    /** The words from where a line [along] these points began to where it ended; null when none lie there. */
    suspend fun under(along: List<PagePoint>): WordsOnScreen? {
        val screen = inked.screen ?: return null
        return inked.wordsBetween(screen.pixelOf(along.first()), screen.pixelOf(along.last()))
    }

    /** The boxes around [words] on the desk's page. */
    fun boxesOf(words: WordsOnScreen): List<ContentBounds> {
        val screen = inked.screen ?: return emptyList()
        return words.boxes.mapNotNull { box ->
            between(screen.onPage(box.left, box.top), screen.onPage(box.right, box.bottom))
        }
    }

    /** The box from one corner to the other; none where a corner lies off the page or the box is nothing. */
    private fun between(from: PagePoint?, to: PagePoint?): ContentBounds? {
        if (from == null || to == null) return null
        return ContentBounds(from.x, from.y, to.x, to.y).takeIf { from.x < to.x && from.y < to.y }
    }

    fun mark(along: List<PagePoint>) {
        scope.launch { under(along)?.let(onMarked) }
    }
}

/** What drawing on the screen does: lines go to the desk, and marked text becomes a highlight of the book's own. */
private class ScreenInk(private val desk: AnnotationDesk, private val words: Words) : InkActions {
    override fun drew(annotation: PageAnnotation) = drewTogether(listOf(annotation))

    override fun drewTogether(annotations: List<PageAnnotation>) {
        if (annotations.size == 1) desk.drew(annotations.single()) else desk.drewTogether(annotations)
    }

    override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) {
        desk.eraseAt(page, at, pageAspect, starts)
    }

    override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = words.mark(listOf(from, to))

    override fun markTextAlong(page: PageIndex, along: List<PagePoint>) = words.mark(along)

    override suspend fun textAlong(page: PageIndex, along: List<PagePoint>): List<ContentBounds> =
        words.under(along)?.let(words::boxesOf).orEmpty()

    /** A note on an EPUB is written about words; pinning one to a spot is not offered here yet. */
    override fun askNote(page: PageIndex, at: PagePoint) = Unit
}

/** What is drawn on the book and the desk as it stands, where drawing is offered, and whether the bar below is out. */
internal class Tools(val drawn: EpubDrawn?, val desk: DeskState?, val bars: Boolean)

/** How the tool box turns the pages: toward a side, and the side the book goes on toward. */
internal class BoxTurns(val onTurn: (Side) -> Unit, val forward: () -> Side)

/**
 * The pages with the tool box of a book with pages around them, where drawing is offered. Its
 * arrows turn the pages as the book goes, and what it does to "this page" it does to the screen.
 */
@Composable
internal fun WithTools(tools: Tools, turns: BoxTurns, pages: @Composable BoxScope.() -> Unit) {
    val drawn = tools.drawn
    val desk = tools.desk
    if (drawn == null || desk == null) {
        Box(Modifier.fillMaxSize(), content = pages)
    } else {
        val actions = ToolbarActions(
            onPrevious = { turns.onTurn(turns.forward().other) },
            onNext = { turns.onTurn(turns.forward()) },
            onDone = drawn.annotating::finish,
            page = { InkScreen.PAGE },
        )
        PagesWithTools(Tooled(drawn.desk, desk, drawn.annotating, actions, Clear(tools.bars)), pages)
    }
}

/** The words as the highlight tool marks them: a highlight of the book's own, with no note asked for. */
internal fun WordsOnScreen.marked() = MarkedText(location, text, chapter = null, wantsNote = false)
