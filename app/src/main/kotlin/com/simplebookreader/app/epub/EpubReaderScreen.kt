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
import com.simplebookreader.app.common.BookScaffold
import com.simplebookreader.app.common.ContentsList
import com.simplebookreader.app.common.PlaceLabel
import com.simplebookreader.domain.library.Book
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
        title = reading?.book?.title.orEmpty(),
        onClose = onClose,
        contents = { close -> if (opened is OpenedEpub.Ready) Contents(opened.session, close) },
        options = { if (reading != null) TextOptionsMenu(reading.typography, viewModel) },
    ) {
        when {
            state == EpubReaderState.Missing -> Text(stringResource(R.string.reader_missing))
            opened == OpenedEpub.Failed -> Text(stringResource(R.string.epub_cannot_open))
            reading != null && opened is OpenedEpub.Ready ->
                PagesWithProgress(opened.session, reading, viewModel::moved)
        }
    }
}

@Composable
private fun Contents(session: EpubSession, close: () -> Unit) {
    val entries = remember(session) { session.tableOfContents() }
    // An EPUB reports its place as an address, not a page, so no entry is marked as being read.
    ContentsList(entries, beingRead = null) { target ->
        session.goTo(target)
        close()
    }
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
