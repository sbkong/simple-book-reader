package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.AnnotationToolbar
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.NoteDialog
import com.irochi.simplebookreader.app.annotate.PenStyles
import com.irochi.simplebookreader.app.annotate.SaveFailedNotice
import com.irochi.simplebookreader.app.annotate.SignatureQuestion
import com.irochi.simplebookreader.app.annotate.SignatureWarning
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.ToolbarActions
import com.irochi.simplebookreader.app.common.AnnotationList
import com.irochi.simplebookreader.app.common.AnnotationListing
import com.irochi.simplebookreader.app.common.BookBar
import com.irochi.simplebookreader.app.common.BookPanel
import com.irochi.simplebookreader.app.common.BookScaffold
import com.irochi.simplebookreader.app.common.BookmarkList
import com.irochi.simplebookreader.app.common.ContentsList
import com.irochi.simplebookreader.app.common.Finding
import com.irochi.simplebookreader.app.common.FoundBar
import com.irochi.simplebookreader.app.common.PanelTab
import com.irochi.simplebookreader.app.common.PlaceLabel
import com.irochi.simplebookreader.app.common.SearchTab
import com.irochi.simplebookreader.app.common.barsChoice
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.throughout
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.domain.reading.entryBeingRead
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(viewModel: ReaderViewModel, tools: ReaderTools, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        is ReaderState.Reading -> OpenBook(current, viewModel, tools, onClose)
        else -> BookScaffold(BookBar("", onClose, marked = null, onToggleBookmark = {}), panel = {}, options = {}) {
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
    val pages = openedPages(reading.book, tools.openPages)
    val lock = remember(pages) { BookLock(pages) }
    LaunchedEffect(lock) { lock.check() }
    if (lock.state == LockState.OPEN) {
        UnlockedBook(reading, pages, ReaderParts(viewModel, tools), onClose)
    } else {
        LockedBook(reading.book.title, lock, onClose)
    }
}

/** What an open book is turned, drawn on and saved with. */
private class ReaderParts(val viewModel: ReaderViewModel, val tools: ReaderTools)

@Composable
private fun UnlockedBook(reading: ReaderState.Reading, pages: PageSource, parts: ReaderParts, onClose: () -> Unit) {
    val viewModel = parts.viewModel
    val tools = parts.tools
    val desk = remember(pages) { tools.deskFor(reading.book, pages.annotations) }
    val deskState by desk.state.collectAsStateWithLifecycle()
    // Whatever is waiting is saved when the reader leaves the book or the app goes to the background.
    LifecycleStartEffect(desk) {
        onStopOrDispose { desk.save() }
    }
    // The search match the reader chose to look at; it stays marked on its page until the reader is done with it.
    val finding = remember(viewModel) { Finding<PageIndex>({ viewModel.goTo(it.target) }) }
    val annotatingNow = rememberSaveable { mutableStateOf(false) }
    val annotating = remember(desk) { Annotating(desk, annotatingNow) }
    var noteAt by remember { mutableStateOf<Pair<PageIndex, PagePoint>?>(null) }
    val scope = rememberCoroutineScope()
    var agreedToSign by rememberSaveable { mutableStateOf(false) }
    val signature = remember(pages) { SignatureWarning(agreedToSign) { agreedToSign = true } }
    // A tap in the middle of the page puts the bars away, and brings them back. They stay while annotating.
    val barsChoice = barsChoice()
    val bars = barsChoice.shown || annotating.on
    val zoomSeen = remember { ZoomSeen() }
    val turning = PageTurning(viewModel::previous, viewModel::next, viewModel::goTo, barsChoice.onToggle, zoomSeen)
    BookScaffold(
        bar = BookBar(reading.book.title, onClose, reading.bookmarked, viewModel::toggleBookmark, shown = bars),
        panel = { close ->
            Panel(reading, PanelSources(pages, desk, deskState, finding), viewModel) { place ->
                viewModel.goTo(place)
                close()
            }
        },
        options = {
            val begin: () -> Unit = { scope.launch { if (signature.allows(pages.signed())) annotating.start() } }
            val toggle: () -> Unit = { if (annotating.on) annotating.finish() else begin() }
            IconButton(onClick = toggle, Modifier.testTag(AnnotateTags.TOGGLE)) {
                Icon(Icons.Filled.Edit, stringResource(R.string.annotate))
            }
            ZoomLockButton(reading.layout, zoomSeen, viewModel)
            ViewOptionsMenu(reading.layout, viewModel) { tools.onExport(reading.book, desk::save) }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            SaveFailedNotice(deskState.saveFailed, desk::save)
            if (annotating.on) {
                val actions = ToolbarActions(turning.onPrevious, turning.onNext, annotating::finish)
                AnnotationToolbar(deskState, desk, actions)
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val actions = inkActions(desk, pages, scope) { page, at -> noteAt = page to at }
                val ink = InkLayer(deskState, actions, tools.wetInk)
                BookPages(reading, pages, finding.found?.hit, turning, ink)
                FoundBar(finding)
                if (bars) PlaceLabel(pagesOf(reading), ReaderTags.PAGE_INDICATOR)
            }
            if (bars) PageSlider(reading.page, reading.book.pageCount, viewModel::goTo)
        }
    }
    SignatureQuestion(signature, annotating::start)
    NoteQuestion(noteAt, desk) { noteAt = null }
}

/**
 * Whether the reader is annotating. It begins with a tool in hand, the one last used in this book
 * or the pen, and ends with the tool put down and everything drawn saved.
 */
private class Annotating(private val desk: AnnotationDesk, now: MutableState<Boolean>) {
    var on by now
        private set

    fun start() {
        on = true
        desk.pick(desk.state.value.startingTool)
    }

    fun finish() {
        on = false
        desk.pick(Tool.NONE)
        desk.save()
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
    /** A line that arrives after the tools were put away has missed their save, so it is saved at once. */
    override fun drew(annotation: PageAnnotation) {
        desk.drew(annotation)
        if (desk.state.value.tool == Tool.NONE) desk.save()
    }

    override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) =
        desk.eraseAt(page, at, pageAspect, starts)

    /** The text between the two points is looked up in the book, then marked. Off the text, nothing happens. */
    override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) {
        scope.launch {
            val boxes = pages.textBoxesBetween(page, from, to)
            if (boxes.isNotEmpty()) desk.drew(PageAnnotation.Highlight(page, boxes, desk.state.value.pens.markerInk))
        }
    }

    override fun askNote(page: PageIndex, at: PagePoint) = askNote(page, at)
}

/** The book's pages, opened once for as long as the book is on screen. */
@Composable
private fun openedPages(book: Book, openPages: (Book) -> PageSource): PageSource {
    val pages = remember(book.id) { openPages(book) }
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
            PanelTab(R.string.book_contents) {
                val entries by produceState(emptyList<TocEntry<PageIndex>>(), pages) { value = pages.outline() }
                ContentsList(entries, entryBeingRead(entries, reading.visible.last())) { goTo(it) }
            },
            PanelTab(R.string.book_bookmarks) {
                BookmarkList(
                    bookmarks = reading.bookmarks,
                    onPick = { bookmark -> (bookmark.place as? BookmarkPlace.Page)?.let { goTo(it.page) } },
                    onRemove = viewModel::remove,
                )
            },
            PanelTab(R.string.book_search) {
                SearchTab(
                    find = pages::search,
                    place = { page -> stringResource(R.string.book_page, page.pageNumber) },
                    onPick = { picked ->
                        sources.finding.show(picked)
                        goTo(picked.hit.target)
                    },
                )
            },
            PanelTab(R.string.book_pages_tab) {
                PagePreviews(
                    pages = pages,
                    pageCount = reading.book.pageCount,
                    showing = reading.visible,
                    cropMargins = reading.layout.cropMargins,
                    onPick = { goTo(it) },
                )
            },
            PanelTab(R.string.book_annotations) {
                val saved by produceState(emptyList<SavedAnnotation>(), pages, sources.deskState.fileRevision) {
                    value = pages.annotations.throughout(reading.book.pageCount)
                }
                val desk = sources.desk
                val waiting = sources.deskState.drafts.pending
                AnnotationList(AnnotationListing(saved, waiting, desk::erase, desk::discard)) {
                    goTo(it.page)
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
