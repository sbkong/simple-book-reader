package com.simplebookreader.app.epub

import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnAttach
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.testTag
import com.simplebookreader.app.R
import com.simplebookreader.app.common.BookBar
import com.simplebookreader.app.common.BookPanel
import com.simplebookreader.app.common.BookScaffold
import com.simplebookreader.app.common.BookmarkList
import com.simplebookreader.app.common.ContentsList
import com.simplebookreader.app.common.PanelTab
import com.simplebookreader.app.common.PlaceLabel
import com.simplebookreader.app.common.SearchTab
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.reading.Bookmark
import com.simplebookreader.domain.reading.BookmarkPlace
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubTypography

private sealed interface OpenedEpub {
    data object Opening : OpenedEpub

    data object Failed : OpenedEpub

    data class Ready(val session: EpubSession) : OpenedEpub
}

@Composable
fun EpubReaderScreen(
    viewModel: EpubReaderViewModel,
    openSession: suspend (Book, EpubLocation?) -> EpubSession?,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reading = state as? EpubReaderState.Reading
    val opened = reading?.let { openedEpub(it, openSession) }
    BookScaffold(
        bar = BookBar(reading?.book?.title.orEmpty(), onClose, reading?.bookmarked, viewModel::toggleBookmark),
        panel = { close -> PanelOnceOpen(reading, opened, viewModel::remove, close) },
        options = { if (reading != null) TextOptionsMenu(reading.typography, viewModel) },
    ) {
        Body(state, opened, viewModel::moved)
    }
}

/** The side panel has nothing to show until the book is open. */
@Composable
private fun PanelOnceOpen(
    reading: EpubReaderState.Reading?,
    opened: OpenedEpub?,
    onRemove: (Bookmark) -> Unit,
    close: () -> Unit,
) {
    if (reading != null && opened is OpenedEpub.Ready) Panel(reading, opened.session, onRemove, close)
}

/** What fills the screen under the top bar: the pages, or why there are none. */
@Composable
private fun Body(state: EpubReaderState, opened: OpenedEpub?, onMoved: (EpubLocation) -> Unit) {
    when {
        state == EpubReaderState.Missing -> Text(stringResource(R.string.reader_missing))
        opened == OpenedEpub.Failed -> Text(stringResource(R.string.epub_cannot_open))
        state is EpubReaderState.Reading && opened is OpenedEpub.Ready ->
            PagesWithProgress(opened.session, state, onMoved)
    }
}

@Composable
private fun Panel(
    reading: EpubReaderState.Reading,
    session: EpubSession,
    onRemove: (Bookmark) -> Unit,
    close: () -> Unit,
) {
    BookPanel(
        listOf(
            PanelTab(R.string.book_contents) {
                val entries = remember(session) { session.tableOfContents() }
                // An EPUB reports its place as an address, not a page, so no entry is marked as being read.
                ContentsList(entries, beingRead = null) { target ->
                    session.goTo(target)
                    close()
                }
            },
            PanelTab(R.string.book_bookmarks) {
                BookmarkList(
                    bookmarks = reading.bookmarks,
                    onPick = { bookmark ->
                        (bookmark.place as? BookmarkPlace.Epub)?.let { session.returnTo(it.location) }
                        close()
                    },
                    onRemove = onRemove,
                )
            },
            PanelTab(R.string.book_search) {
                SearchTab(
                    search = session::search,
                    place = { stringResource(R.string.epub_progress, it.percent) },
                    onPick = { hit ->
                        session.showFound(hit.target)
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
        value = openSession(reading.book, reading.place)?.let { OpenedEpub.Ready(it) } ?: OpenedEpub.Failed
    }
    return opened
}

@Composable
private fun PagesWithProgress(
    session: EpubSession,
    reading: EpubReaderState.Reading,
    onMoved: (EpubLocation) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Pages(session, reading.typography, onMoved)
        PlaceLabel(stringResource(R.string.epub_progress, reading.percent), EpubTags.PROGRESS)
    }
}

/**
 * The engine draws the pages into an ordinary view. They are on screen only while the app is
 * visible: taking them off when it stops keeps the engine's screen parts out of saved state, which
 * could not be restored without the open book.
 */
@Composable
private fun Pages(session: EpubSession, typography: EpubTypography, onMoved: (EpubLocation) -> Unit) {
    val latestTypography by rememberUpdatedState(typography)
    var container by remember { mutableStateOf<View?>(null) }
    DisposableEffect(session) {
        onDispose {
            session.hide()
            session.close()
        }
    }
    LaunchedEffect(session) { session.location.collect(onMoved) }
    LaunchedEffect(session, typography) { session.apply(typography) }
    AndroidView(
        factory = { context -> FrameLayout(context).apply { id = View.generateViewId() }.also { container = it } },
        modifier = Modifier.fillMaxSize().testTag(EpubTags.PAGES),
    )
    container?.let { view ->
        LifecycleStartEffect(session, view) {
            view.doOnAttach { session.show(view, latestTypography) }
            onStopOrDispose { session.hide() }
        }
    }
}
