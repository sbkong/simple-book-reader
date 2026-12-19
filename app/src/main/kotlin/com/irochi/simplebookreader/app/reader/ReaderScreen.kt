package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.BoxClearance
import com.irochi.simplebookreader.app.annotate.BoxSeat
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.LocalPagesOnScreen
import com.irochi.simplebookreader.app.annotate.LocalPointedOut
import com.irochi.simplebookreader.app.annotate.LocalSelectionSpot
import com.irochi.simplebookreader.app.annotate.LocalTouchesOutside
import com.irochi.simplebookreader.app.annotate.ModeIcon
import com.irochi.simplebookreader.app.annotate.NoteDialog
import com.irochi.simplebookreader.app.annotate.PagesOnScreen
import com.irochi.simplebookreader.app.annotate.PenHand
import com.irochi.simplebookreader.app.annotate.PointedOut
import com.irochi.simplebookreader.app.annotate.PointingOut
import com.irochi.simplebookreader.app.annotate.SelectionBar
import com.irochi.simplebookreader.app.annotate.SelectionSpot
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.ToolBox
import com.irochi.simplebookreader.app.annotate.ToolBoxFrame
import com.irochi.simplebookreader.app.annotate.ToolbarActions
import com.irochi.simplebookreader.app.annotate.TouchesOutside
import com.irochi.simplebookreader.app.annotate.besideSelection
import com.irochi.simplebookreader.app.annotate.shownOn
import com.irochi.simplebookreader.app.annotate.pagesTurned
import com.irochi.simplebookreader.app.annotate.tellingTouchesTo
import com.irochi.simplebookreader.app.common.AnnotationList
import com.irochi.simplebookreader.app.common.AnnotationListing
import com.irochi.simplebookreader.app.common.BookBar
import com.irochi.simplebookreader.app.common.BookPanel
import com.irochi.simplebookreader.app.common.BookScaffold
import com.irochi.simplebookreader.app.common.BookmarkList
import com.irochi.simplebookreader.app.common.BottomFloat
import com.irochi.simplebookreader.app.common.ContentsList
import com.irochi.simplebookreader.app.common.FLOATING_BAR
import com.irochi.simplebookreader.app.common.Finding
import com.irochi.simplebookreader.app.common.FoundBar
import com.irochi.simplebookreader.app.common.LocalClearTop
import com.irochi.simplebookreader.app.common.LocalTopGap
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.PanelTab
import com.irochi.simplebookreader.app.common.SearchTab
import com.irochi.simplebookreader.app.common.barsChoice
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.pointedOutAmong
import com.irochi.simplebookreader.domain.annotation.throughout
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.domain.reading.entryBeingRead
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(viewModel: ReaderViewModel, tools: ReaderTools, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        is ReaderState.Reading -> OpenBook(current, viewModel, tools, onClose)
        else -> BookScaffold(BookBar(onClose, marked = null, onToggleBookmark = {}), panel = {}, options = {}) {
            if (current == ReaderState.Missing) Text(stringResource(R.string.reader_missing))
        }
    }
}

/** The book once its file is open; a book kept protected asks for its password first. */
@Composable
private fun OpenBook(
    reading: ReaderState.Reading,
    viewModel: ReaderViewModel,
    tools: ReaderTools,
    onClose: () -> Unit,
) {
    val pages = openedPages(reading, tools.openPages)
    val lock = remember(pages) { BookLock(pages) }
    LaunchedEffect(lock) { lock.check() }
    if (lock.state == LockState.OPEN) {
        val desk = remember(pages) { tools.deskFor(reading.book, pages.annotations) }
        // The book comes laid out as books are that have no layout of their own, where that is known.
        val comes = LocalLayoutForAll.current?.layout ?: reading.layout
        // The settings, opened from this book, show the book itself, as it is laid out, and change that.
        // What the reader chooses in the list of what is drawn is pointed out on its page.
        val pointed = remember(pages) { PointedOut() }
        PointingOut(pointed)
        CompositionLocalProvider(
            LocalLayoutChoice provides LayoutChoice(reading.layout, viewModel, comes),
            LocalBookBeingRead provides BookBeingRead(reading, pages) { desk.state.value.drafts.pending },
            LocalPointedOut provides pointed,
        ) {
            UnlockedBook(reading, pages, ReaderParts(viewModel, tools, desk), onClose)
        }
    } else {
        LockedBook(reading.book.title, lock, onClose)
    }
}

/** What an open book is turned and drawn on with. */
private class ReaderParts(val viewModel: ReaderViewModel, val tools: ReaderTools, val desk: AnnotationDesk)

@Composable
private fun UnlockedBook(reading: ReaderState.Reading, pages: PageSource, parts: ReaderParts, onClose: () -> Unit) {
    val viewModel = parts.viewModel
    val tools = parts.tools
    val desk = parts.desk
    val deskState by desk.state.collectAsStateWithLifecycle()
    // The search match the reader chose to look at; it stays marked on its page until the reader is done with it.
    val finding = remember(viewModel) { Finding<PageIndex>({ viewModel.goTo(it.target) }) }
    val annotatingNow = rememberSaveable { mutableStateOf(false) }
    val annotating = remember(desk) { Annotating(desk, annotatingNow) }
    var noteAt by remember { mutableStateOf<Pair<PageIndex, PagePoint>?>(null) }
    var sliding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pageEditing = remember(parts.viewModel, annotating) { PageEditing(scope, parts, annotating) }
    // A tap in the middle of the page puts the bars away, and brings them back. They stay while annotating.
    val barsChoice = barsChoice()
    val bars = barsChoice.shown
    val zoomSeen = remember { ZoomSeen() }
    val turning = PageTurning(viewModel::previous, viewModel::next, viewModel::goTo, barsChoice.onToggle, zoomSeen)
    BookScaffold(
        bar = BookBar(onClose, reading.bookmarked, viewModel::toggleBookmark, shown = bars),
        panel = { close ->
            Panel(reading, PanelSources(pages, desk, deskState, finding), viewModel) { place ->
                viewModel.goTo(place)
                close()
            }
        },
        options = {
            val toggle: () -> Unit = { if (annotating.on) annotating.finish() else annotating.start() }
            IconButton(onClick = toggle, Modifier.testTag(AnnotateTags.TOGGLE)) {
                ModeIcon(annotating.on)
            }
            ZoomLockButton(reading.layout, zoomSeen, viewModel)
            val deeds = scope.deedsWith(tools.onExport, pageEditing::ask) {
                ExportRequest(reading.book, pages.signed(), desk::settled)
            }
            ViewOptionsMenu(deeds)
        },
    ) {
        val onScreen = reading.visible
        // What is picked and the steps taken belong to the pages in front of the reader.
        LaunchedEffect(onScreen) { desk.selecting.pagesTurned() }
        val steps = Triple(turning.onPrevious, turning.onNext, annotating::finish)
        val boxActions = ToolbarActions(steps.first, steps.second, steps.third, { onScreen.first() }) { onScreen }
        // What floats along the bottom comes and goes with the buttons at the top, and stays while it is held.
        val placeShown = bars || sliding
        PagesWithTools(Tooled(desk, deskState, annotating, boxActions, Clear(placeShown))) {
            val actions = inkActions(desk, pages, scope) { page, at -> noteAt = page to at }
            // What fingers do while annotating is the reader's one choice: with only the pen drawing
            // they read on, turning and enlarging the page; otherwise they draw as the pen does.
            val pen = PenHand(annotating.on && deskState.pens.penOnly, annotating::start, tools.restingHand)
            val ink = InkLayer(deskState, actions, tools.wetInk, desk.selecting, desk.touchUps, pen)
            PagesLeaptThrough(sliding) { BookPages(reading, pages, finding.found?.hit, turning, ink) }
            FoundBar(finding)
        }
        if (placeShown) {
            BottomFloat(pagesOf(reading), ReaderTags.PAGE_INDICATOR) {
                PageSlider(reading.page, reading.book.pageCount, { sliding = it }, viewModel::goTo)
            }
        }
    }
    NoteQuestion(noteAt, desk) { noteAt = null }
    PageEditDialog(pageEditing.asked(reading))
}

/**
 * Changing the pages of the book on screen. What was drawn is written down first, since it goes
 * with the pages; then the change is made and the screen told what the book is now.
 */
private class PageEditing(
    private val scope: CoroutineScope,
    private val parts: ReaderParts,
    private val annotating: Annotating,
) {
    private var step by mutableStateOf(PageEditStep.AWAY)

    fun ask() {
        step = PageEditStep.CHOOSING
    }

    fun asked(reading: ReaderState.Reading): PageEditAsk {
        val book = reading.book
        val changes = parts.tools.pageChanges
        val takeBack = { work(reading.page) { changes.takeBack(book) } }.takeIf { changes.canTakeBack(book) }
        val make: (PageEdit) -> Unit = { edit -> work(edit.shownAfter(book.pageCount)) { changes.make(book, edit) } }
        return PageEditAsk(reading.visible, book.pageCount, step, make, { step = PageEditStep.AWAY }, takeBack)
    }

    /** Does [change] to the book and then shows the page [show], or the nearest there is. */
    private fun work(show: PageIndex, change: suspend () -> Book?) {
        step = PageEditStep.WORKING
        scope.launch {
            annotating.finish()
            annotating.desk.settled().join()
            val after = change()
            step = if (after == null) PageEditStep.FAILED else PageEditStep.AWAY
            if (after != null) parts.viewModel.pagesChanged(after, show)
        }
    }
}

/** What the tool box around the pages works with, and whether it is out. */
private class Tooled(
    val desk: AnnotationDesk,
    val state: DeskState,
    val annotating: Annotating,
    val actions: ToolbarActions,
    val clear: Clear,
) {
    val out: Boolean get() = annotating.on
}

/** What floats over the pages just now, apart from the book's buttons, and must be kept clear of: the bar below. */
private class Clear(val bottom: Boolean)

/**
 * The pages with the tool box along one side of them while annotating, where the reader last put
 * it, and over the pages the bar for what is picked out with the selection tool.
 */
@Composable
private fun PagesWithTools(tooled: Tooled, pages: @Composable BoxScope.() -> Unit) {
    val desk = tooled.desk
    val pens = tooled.state.pens
    val outside = remember { TouchesOutside() }
    val spot = remember { SelectionSpot() }
    val onScreen = remember { PagesOnScreen() }
    ToolBoxOnShow(tooled.out, tooled.annotating::start, tooled.annotating::finish)
    CompositionLocalProvider(
        LocalSelectionSpot provides spot,
        LocalTouchesOutside provides outside,
        LocalPagesOnScreen provides onScreen,
    ) {
        // A touch on the tool box or the pages is a touch outside whatever panel is open.
        Box(Modifier.fillMaxSize().tellingTouchesTo(outside)) {
            val seat = BoxSeat(pens.more.side, clearOf(tooled.clear)) {
                desk.set(pens.copy(more = pens.more.copy(side = it)))
            }
            ToolBoxFrame(
                seat = seat,
                box = { if (tooled.out) ToolBox(tooled.state, desk, tooled.actions) },
                over = {
                    Box(Modifier.fillMaxSize().onGloballyPositioned { spot.area = it.boundsInRoot() }) {
                        // The bar for what is picked stands beside it, and at the top when nothing is.
                        if (tooled.out) SelectionBar(tooled.state, desk, tooled.actions, Modifier.besideSelection(spot))
                    }
                },
            ) { Box(Modifier.fillMaxSize(), content = pages) }
        }
    }
}

/** The room the tool box leaves at the top and the bottom for what floats there. */
@Composable
private fun clearOf(clear: Clear): BoxClearance {
    val top = LocalClearTop.current
    val bottom = if (clear.bottom) FLOATING_BAR + PLACE_LABEL.dp else 0.dp
    val gap = LocalTopGap.current?.room?.roundToIntRect()
    return with(LocalDensity.current) { BoxClearance(top.roundToPx(), bottom.roundToPx(), gap) }
}

/** The room the label that says where the reader is takes above the bar at the bottom. */
private const val PLACE_LABEL = 32

/**
 * Whether the reader is annotating. It begins with a tool in hand, the one last used in this book
 * or the pen, and ends with the tool put down. What was drawn is kept as it is drawn.
 */
private class Annotating(val desk: AnnotationDesk, now: MutableState<Boolean>) {
    var on by now
        private set

    fun start() {
        on = true
        desk.pick(desk.state.value.startingTool)
    }

    fun finish() {
        on = false
        desk.pick(Tool.NONE)
    }
}

/** Asks for the text of the note the reader is pinning at [place], if they are pinning one. */
@Composable
private fun NoteQuestion(place: Pair<PageIndex, PagePoint>?, desk: AnnotationDesk, onAnswered: () -> Unit) {
    val (page, at) = place ?: return
    NoteDialog(
        onSave = { text ->
            desk.drew(PageAnnotation.Note(page, at, text))
            onAnswered()
        },
        onDismiss = onAnswered,
    )
}

/** What drawing on a page does: most of it goes straight to the desk. */
private fun inkActions(
    desk: AnnotationDesk,
    pages: PageSource,
    scope: CoroutineScope,
    askNote: (PageIndex, PagePoint) -> Unit,
) = object : InkActions {
    /** One line is a stroke of one stretch. */
    override fun drew(annotation: PageAnnotation) = drewTogether(listOf(annotation))

    /**
     * The stretches of one stroke are kept together, so one undo takes the stroke back whole. A
     * highlighter or tape line the reader wants fitted to the text is then measured against the
     * text under it and made that thick, all its stretches alike, within the same step.
     */
    override fun drewTogether(annotations: List<PageAnnotation>) {
        // Kept at once, as drawn, so the line never leaves the page; measuring the text takes a moment.
        if (annotations.size == 1) desk.drew(annotations.single()) else desk.drewTogether(annotations)
        if (annotations.any { fitsText(it, desk.state.value.pens.more) }) {
            scope.launch { desk.touchUps.fitted(annotations, fittedTogether(annotations, pages)) }
        }
    }

    override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) =
        desk.eraseAt(page, at, pageAspect, starts)

    override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = markTextAlong(page, listOf(from, to))

    /** The text the line ran over is looked up in the book, then marked. Off the text, nothing happens. */
    override fun markTextAlong(page: PageIndex, along: List<PagePoint>) {
        scope.launch {
            val boxes = textAlong(page, along)
            if (boxes.isNotEmpty()) desk.drew(PageAnnotation.Highlight(page, boxes, desk.state.value.pens.markerInk))
        }
    }

    override suspend fun textAlong(page: PageIndex, along: List<PagePoint>): List<ContentBounds> =
        pages.textBoxesBetween(page, along.first(), along.last(), along.drop(1).dropLast(1))

    override fun askNote(page: PageIndex, at: PagePoint) = askNote(page, at)
}

/** The book's pages, opened once for as long as the book is on screen, and anew when its file was changed. */
@Composable
private fun openedPages(reading: ReaderState.Reading, openPages: (Book) -> PageSource): PageSource {
    val pages = remember(reading.book.id, reading.revision) { openPages(reading.book) }
    DisposableEffect(pages) { onDispose { pages.close() } }
    return pages
}

/** [goTo] takes the page to show and, when the page was chosen from a search, the match to mark on it. */
@Composable
private fun Panel(
    reading: ReaderState.Reading,
    sources: PanelSources,
    viewModel: ReaderViewModel,
    goTo: (PageIndex) -> Unit,
) {
    val pages = sources.pages
    BookPanel(
        listOf(
            PanelTab(R.string.book_contents, LineIcons.Contents) {
                val entries by produceState(emptyList<TocEntry<PageIndex>>(), pages) { value = pages.outline() }
                ContentsList(entries, entryBeingRead(entries, reading.visible.last())) { goTo(it) }
            },
            PanelTab(R.string.book_bookmarks, LineIcons.Star) {
                BookmarkList(
                    bookmarks = reading.bookmarks,
                    onPick = { bookmark -> (bookmark.place as? BookmarkPlace.Page)?.let { goTo(it.page) } },
                    onRemove = viewModel::remove,
                )
            },
            PanelTab(R.string.book_search, LineIcons.Search) {
                SearchTab(
                    find = pages::search,
                    place = { page -> stringResource(R.string.book_page, page.pageNumber) },
                    onPick = { picked ->
                        sources.finding.show(picked)
                        goTo(picked.hit.target)
                    },
                )
            },
            PanelTab(R.string.book_pages_tab, LineIcons.Pages) {
                val look = PreviewLook(reading.visible, reading.layout.cropMargins) { page ->
                    shownOn(page, sources.deskState.copy(selection = null))
                }
                PagePreviews(pages, reading.book.pageCount, look) { goTo(it) }
            },
            PanelTab(R.string.book_annotations, LineIcons.Edit) {
                val inFile by produceState(emptyList<SavedAnnotation>(), pages, sources.deskState.fileRevision) {
                    value = pages.annotations.throughout(reading.book.pageCount)
                }
                val desk = sources.desk
                val drawn = sources.deskState.drafts.pending
                val pointed = LocalPointedOut.current
                AnnotationList(AnnotationListing(inFile, drawn, desk::erase, desk::discard)) { picked ->
                    goTo(picked.page)
                    // A stroke is one thing: where it runs on over the next page, it is shown there too.
                    val ofFile = inFile.map { it.annotation }
                    pointed?.at(picked.pointedOutAmong(ofFile + drawn), ofFile = picked in ofFile)
                }
            },
        ),
    )
}

/** Where the side panel's tabs get what they show. */
private class PanelSources(
    val pages: PageSource,
    val desk: AnnotationDesk,
    val deskState: DeskState,
    val finding: Finding<PageIndex>,
)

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
