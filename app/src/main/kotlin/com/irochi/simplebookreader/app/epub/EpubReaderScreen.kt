package com.irochi.simplebookreader.app.epub

import com.irochi.simplebookreader.app.common.presence
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnAttach
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookBar
import com.irochi.simplebookreader.app.common.BookPanel
import com.irochi.simplebookreader.app.common.BookScaffold
import com.irochi.simplebookreader.app.common.BookmarkList
import com.irochi.simplebookreader.app.common.BottomFloat
import com.irochi.simplebookreader.app.common.ContentsList
import com.irochi.simplebookreader.app.common.Finding
import com.irochi.simplebookreader.app.common.FoundBar
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.PanelTab
import com.irochi.simplebookreader.app.common.ProgressSlider
import com.irochi.simplebookreader.app.common.SearchTab
import com.irochi.simplebookreader.app.common.barsChoice
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.chapterBeingRead
import com.irochi.simplebookreader.domain.reading.chapterTitleAt
import kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.merge

private sealed interface OpenedEpub {
    data object Opening : OpenedEpub

    data object Failed : OpenedEpub

    data class Ready(val session: EpubSession) : OpenedEpub
}

/**
 * What the screen needs besides the book's own state: how to open the book, its highlights, and
 * how to ask the reader where notes should go or come from.
 */
class EpubTools(
    val openSession: suspend (Book, EpubLocation?) -> EpubSession?,
    val marks: EpubMarksViewModel,
    /** Drawing by hand on the pages; null where that is not offered. */
    val drawing: EpubDrawing? = null,
    val onShare: (NotesRequest) -> Unit,
)

@Composable
fun EpubReaderScreen(viewModel: EpubReaderViewModel, tools: EpubTools, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val marks by tools.marks.state.collectAsStateWithLifecycle()
    val reading = state as? EpubReaderState.Reading
    val opened = reading?.let { openedEpub(it, tools.openSession) }
    val open = openBook(reading, opened, marks)
    val drawn = drawnOn(open?.session, reading, tools.drawing)
    val bars = barsShown(open?.session) || drawn.on
    BookScaffold(
        bar = barFor(reading, BarActions(onClose, viewModel::toggleBookmark), bars),
        panel = { close ->
            open?.let { Panel(it, PanelActions(viewModel::remove, tools.marks::remove, close), drawn) }
        },
        options = {
            DrawButton(drawn)
            reading?.let { TextOptionsMenu(it.typography, viewModel) }
            open?.let { book ->
                val onExport = { kind: NotesExport -> tools.onShare(book.export(kind, strokesOf(drawn))) }
                NotesMenu(onExport) { tools.onShare(book.import(strokesOf(drawn))) }
            }
        },
    ) {
        Body(state, opened, open, Shown(bars, viewModel::moved, Drawing(drawn, tools.marks)))
        open?.let { Marks(it.session, marks, tools.marks) }
    }
}

private class BarActions(val onClose: () -> Unit, val onToggleBookmark: () -> Unit)

/** The top bar of an EPUB; until the book is read from the library it has no bookmark button. */
private fun barFor(reading: EpubReaderState.Reading?, actions: BarActions, shown: Boolean): BookBar {
    return BookBar(actions.onClose, reading?.bookmarked, actions.onToggleBookmark, shown = shown)
}

/** Whether the top bar is on screen: a tap in the middle of the page puts it away and brings it back. */
@Composable
private fun barsShown(session: EpubSession?): Boolean {
    val choice = barsChoice()
    val toggle by rememberUpdatedState(choice.onToggle)
    LaunchedEffect(session) { session?.middleTaps?.collect { toggle() } }
    return choice.shown
}

/** The side panel, the notes menu and the highlights have nothing to work on until the book is open. */
@Composable
private fun openBook(reading: EpubReaderState.Reading?, opened: OpenedEpub?, marks: MarksState): OpenBook? {
    if (reading == null || opened !is OpenedEpub.Ready) return null
    val session = opened.session
    val book = session.finding
    val finding = remember(session) { Finding<EpubLocation>({ book.showFound(it.target) }, book::clearFound) }
    return OpenBook(reading, session, marks, finding)
}

/** A book that is open and on screen, with its highlights and the search match being looked at. */
private class OpenBook(
    val reading: EpubReaderState.Reading,
    val session: EpubSession,
    val marks: MarksState,
    val finding: Finding<EpubLocation>,
) {
    private fun shelf(strokes: List<TiedStroke>) =
        NotesShelf(reading.book, marks.highlights, session.sharing, reading.bookmarks, strokes)

    /** Taking the book's notes out, [strokes] being what is drawn in it by hand. */
    fun export(kind: NotesExport, strokes: List<TiedStroke>): NotesRequest = NotesRequest.Export(kind, shelf(strokes))

    fun import(strokes: List<TiedStroke>): NotesRequest = NotesRequest.Import(shelf(strokes))
}

private class PanelActions(
    val onRemoveBookmark: (Bookmark) -> Unit,
    val onRemoveHighlight: (EpubHighlight) -> Unit,
    val close: () -> Unit,
)

/** What fills the screen under the top bar: the pages, or why there are none. */
@Composable
private fun Body(state: EpubReaderState, opened: OpenedEpub?, open: OpenBook?, shown: Shown) {
    when {
        state == EpubReaderState.Missing -> Text(stringResource(R.string.reader_missing))
        opened == OpenedEpub.Failed -> Text(stringResource(R.string.epub_cannot_open))
        open != null -> PagesWithProgress(open, shown)
    }
}

@Composable
private fun Panel(open: OpenBook, actions: PanelActions, drawn: EpubDrawn?) {
    val session = open.session
    val close = actions.close
    val entries = remember(session) { session.tableOfContents() }
    BookPanel(
        listOf(
            PanelTab(R.string.book_contents, LineIcons.Contents) {
                val beingRead = open.reading.place?.let { chapterBeingRead(entries, it.locator) }
                ContentsList(entries, beingRead) { target ->
                    session.goTo(target)
                    close()
                }
            },
            PanelTab(R.string.book_bookmarks, LineIcons.Bookmark) {
                BookmarkList(
                    bookmarks = open.reading.bookmarks,
                    onPick = { bookmark ->
                        (bookmark.place as? BookmarkPlace.Epub)?.let { session.returnTo(it.location) }
                        close()
                    },
                    onRemove = actions.onRemoveBookmark,
                    chapterOf = { bookmark -> chapterOf(bookmark, entries) },
                )
            },
            PanelTab(R.string.book_annotations, LineIcons.Edit) {
                HighlightList(
                    highlights = open.marks.highlights,
                    onPick = { highlight ->
                        session.returnTo(highlight.location)
                        close()
                    },
                    onRemove = actions.onRemoveHighlight,
                    drawn = drawnListed(drawn, open.reading.book.id, WhenChosen(session::returnTo, close)),
                )
            },
            PanelTab(R.string.book_search, LineIcons.Search) {
                SearchTab(
                    find = session.finding::search,
                    place = { stringResource(R.string.epub_progress, it.percent) },
                    onPick = { picked ->
                        open.finding.show(picked)
                        close()
                    },
                )
            },
        ),
    )
}

/** Opens the book once per book, at the latest place known, which is also right when it is closed and opened again. */
@Composable
private fun openedEpub(
    reading: EpubReaderState.Reading,
    openSession: suspend (Book, EpubLocation?) -> EpubSession?,
): OpenedEpub {
    val opened by produceState<OpenedEpub>(OpenedEpub.Opening, reading.book.id) {
        value = openSession(reading.book, reading.place)?.let { OpenedEpub.Ready(LeavingTold(it)) } ?: OpenedEpub.Failed
    }
    return opened
}

/** The chapter an EPUB bookmark is in, by the name the contents give it. */
private fun chapterOf(bookmark: Bookmark, contents: List<TocEntry<String>>): String? =
    (bookmark.place as? BookmarkPlace.Epub)?.let { chapterTitleAt(contents, it.location.locator) }

@Composable
private fun PagesWithProgress(open: OpenBook, shown: Shown) {
    val reading = open.reading
    // The pages have the whole screen; the label and the bar float over them, so the text is not
    // laid out anew whenever they come and go.
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clipToBounds()) {
            val turn = remember(open.session) { EpubTurn() }
            var width by remember { mutableIntStateOf(0) }
            // The pages say where the reader is once their text is on screen; until then they are still coming.
            var arrived by remember(open.session) { mutableStateOf(false) }
            var moves by remember(open.session) { mutableIntStateOf(0) }
            val onMoved: (EpubLocation) -> Unit = {
                arrived = true
                moves++
                shown.onMoved(it)
            }
            val drawn = shown.drawing.drawn
            val desk = deskOf(drawn)
            // What was drawn on the pages is kept tied to their letters, and drawn over them where those stand now.
            val inked = inkedOf(drawn, open.session)
            InStepWithThePages(inked, open.session, lies = reading.typography to moves)
            // What a hand asks of the pages: taps and drags while reading, and turns while drawing, one after another.
            val asked = remember(open.session) {
                MutableSharedFlow<PageAsk>(extraBufferCapacity = ASKS_KEPT, onBufferOverflow = DROP_OLDEST)
            }
            val turned = Turned(turn, inked, asked)
            // Turned while drawing, the pages turn as they do while reading: with the effect, their lines with them.
            val onTurn = { side: Side -> check(asked.tryEmit(PageAsk.Turn(side))) }
            val asks = DrawnOnAsks(onTurn, shown.drawing.marks::marked, open.marks.highlights)
            val turns = BoxTurns(onTurn) { open.session.openPages.forward }
            val tools = Tools(drawn, desk, shown.bars)
            WithTools(tools, turns) {
                val pen = PenOnPages(penTurnsOf(desk), takenOf(drawn))
                Pages(open.session, reading.typography, PagesShown(onMoved, turned, pen) { width = it })
                InkOnPages(tools, asks, inked)
                TurnCurtain(turn, width)
                if (!arrived) CircularProgressIndicator(Modifier.align(Alignment.Center).testTag(EpubTags.LOADING))
                FoundBar(open.finding)
            }
        }
        // The same bar a PDF has along the bottom, here by how far through the book the reader is.
        presence(shown.bars)?.let { seen ->
            BottomFloat(stringResource(R.string.epub_progress, reading.percent), EpubTags.PROGRESS, seen) {
                ProgressSlider(reading.place?.progress ?: 0f, open.session::goToProgress)
            }
        }
    }
}

/**
 * How the pages are shown: with the bars and the progress label or without, who hears where the
 * reader is, and the drawing by hand on them, where that is offered.
 */
private class Shown(val bars: Boolean, val onMoved: (EpubLocation) -> Unit, val drawing: Drawing)

/** What is drawn on the book, where drawing is offered, and who keeps the words the reader marks while drawing. */
private class Drawing(val drawn: EpubDrawn?, val marks: EpubMarksViewModel)

/** The turn the pages are part of, and what is drawn over them, which turns with them. */
private class Turned(val turn: EpubTurn, val inked: StrokesOnScreen, val asked: MutableSharedFlow<PageAsk>)

/** Who hears where the reader is, the turn the pages are part of, and who hears how wide they are. */
private class PagesShown(
    val onMoved: (EpubLocation) -> Unit,
    val turned: Turned,
    val pen: PenOnPages,
    val onWidth: (Int) -> Unit,
)

/**
 * The engine draws the pages into an ordinary view. They are on screen only while the app is
 * visible: taking them off when it stops keeps the engine's screen parts out of saved state, which
 * could not be restored without the open book.
 */
@Composable
private fun Pages(session: EpubSession, typography: EpubTypography, shown: PagesShown) {
    val onMoved = shown.onMoved
    val turn = shown.turned.turn
    val inked = shown.turned.inked
    val effect by rememberUpdatedState(LocalTurnChoice.current?.effect ?: TurnEffect.NONE)
    var width by remember { mutableIntStateOf(0) }
    val latestTypography by rememberUpdatedState(typography)
    val paper = LocalPaper.current
    val latestPaper by rememberUpdatedState(paper)
    var container by remember { mutableStateOf<View?>(null) }
    val drags = shown.turned.asked
    DisposableEffect(session) {
        onDispose {
            session.hide()
            session.close()
        }
    }
    LaunchedEffect(session) { session.location.collect(onMoved) }
    LaunchedEffect(session, typography) { session.apply(typography) }
    LaunchedEffect(session, paper) { session.paper = paper }
    AndroidView(
        factory = { context ->
            PagesFrame(context).apply {
                id = View.generateViewId()
                onAsk = { check(drags.tryEmit(it)) }
                container = this
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                width = it.width
                inked.size = it
                shown.onWidth(it.width)
            }
            .testTag(EpubTags.PAGES),
        update = {
            it.penTurns = shown.pen.turns
            it.inkTakes = shown.pen.inkTakes
        },
    )
    container?.let { view ->
        LaunchedEffect(session, view) {
            // Taps at the sides come from the pages themselves, drags from the frame that holds them.
            turn.follow(merge(session.asks, drags), stageOf(session, view, inked, PagesLaid({ effect }, { width })))
        }
    }
    container?.let { view ->
        LifecycleStartEffect(session, view) {
            view.doOnAttach {
                session.paper = latestPaper
                session.show(view, latestTypography)
            }
            onStopOrDispose { session.hide() }
        }
    }
}

/** A drag reports every move of the finger; more than this many waiting are not worth keeping. */
private const val ASKS_KEPT = 64
