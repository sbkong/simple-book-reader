package com.irochi.simplebookreader.app

import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.irochi.simplebookreader.app.annotate.ExportMessage
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.annotate.ExportTelling
import com.irochi.simplebookreader.app.common.AppTheme
import com.irochi.simplebookreader.app.common.LocalBarsChoice
import com.irochi.simplebookreader.app.common.LocalFloatTop
import com.irochi.simplebookreader.app.common.LocalFullScreenChoice
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.TAB_STRIP_HEIGHT
import com.irochi.simplebookreader.app.common.TurnChoice
import com.irochi.simplebookreader.app.epub.EpubInkViewModel
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.NotesRequest
import com.irochi.simplebookreader.app.epub.message
import com.irochi.simplebookreader.app.library.LibraryScreen
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.app.sample.LocalSampleOffered
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.OpenTab
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ScreenShape
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/** A FragmentActivity because the EPUB engine shows its pages through a fragment. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject
    lateinit var container: AppContainer

    private val openBooks: TabsViewModel by viewModels()
    private val look: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The app's opening picture stays up until it is known which books were open and which
        // look was chosen, so the reader never sees an empty screen or the wrong colours in between.
        holdFirstFrameUntil(findViewById(android.R.id.content)) { readyToShow(openBooks.tabs, look.read) }
        setContent {
            ThemedApp(look) {
                BarsMatching(LocalPaper.current)
                EdgesFor(look.fullScreen)
                WithPenChoice(container.storage.pens) {
                    val ways = LocalPenChoice.current?.chosen.orEmpty()
                    PenKeptFromGoingBack(PenHabit.KEPT_FROM_GOING_BACK in ways) {
                        WithKeptChoices(container) {
                            // The sample of the app's look is for a build still being shaped, not a released one.
                            CompositionLocalProvider(LocalSampleOffered provides beingShaped()) {
                                ReaderApp(container) { uri -> candidateFor(contentResolver, uri) }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Whether this is a build that can be looked into as it runs, as the ones put on a tablet by hand are. */
    private fun beingShaped(): Boolean = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /**
     * In full screen the device's own bars are put away, the clock and notices at the top and the
     * buttons at the bottom; a swipe in from an edge shows them for a moment.
     */
    @Composable
    private fun EdgesFor(fullScreen: Boolean) {
        LaunchedEffect(fullScreen) {
            val edges = WindowCompat.getInsetsController(window, window.decorView)
            edges.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val bars = WindowInsetsCompat.Type.systemBars()
            if (fullScreen) edges.hide(bars) else edges.show(bars)
        }
    }

    /** The clock and icons at the screen's edges are drawn light on a dark look and dark otherwise. */
    @Composable
    private fun BarsMatching(paper: Paper) {
        SideEffect {
            val transparent = Color.TRANSPARENT
            val style = if (paper == Paper.DARK) {
                SystemBarStyle.dark(transparent)
            } else {
                SystemBarStyle.light(transparent, transparent)
            }
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    }
}

/**
 * Shows [content] in the look the reader chose, which is the device's own until they choose and
 * for the moment it takes to read their choice.
 */
@Composable
internal fun ThemedApp(look: ThemeViewModel, content: @Composable () -> Unit) {
    val turn = TurnChoice(look.turnEffect, look::chooseTurn)
    AppTheme(look.themeChoice(), turn, look.barsChoice(), look.fullScreenChoice()) {
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }
}

@Composable
private fun ReaderApp(container: AppContainer, candidateFor: (Uri) -> ImportCandidate) {
    val open: TabsViewModel = hiltViewModel()
    // Nothing is drawn for the moment it takes to read which books were open last time.
    val tabs = open.tabs ?: return
    val library: LibraryViewModel = hiltViewModel()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) library.import(candidateFor(uri))
    }
    val change: (OpenTabs) -> Unit = open::change
    val toLibrary = { open.change(tabs.library()) }
    val shown = tabs.shown
    val reading = readingNow(book = shown != null)
    val row = @Composable { OpenBooksRow(tabs, container.keys, change) }
    val floating = reading.floatingRow(tabs.tabs.isNotEmpty())
    Box {
        Column {
            if (reading.showsOpenBooks && !reading.openBooksFloat) row()
            Box(Modifier.weight(1f).consumeWindowInsets(insetsTakenBy(tabs))) {
                if (shown == null) {
                    val shelf = shelfActions(open::alter, container.keys) { picker.launch(BOOK_MIME_TYPES) }
                    LibraryScreen(viewModel = library, covers = container.covers, shelf = shelf)
                } else {
                    BookUnderRow(floating, shown, container, toLibrary)
                }
            }
        }
        // Where the row comes and goes with the bars it floats over the book, which keeps its place.
        if (floating) row()
        // The app starts at the library; the book that was being read is one answer away.
        ContinueAsked(open.offered, open::goOn, open::stay)
    }
}

/**
 * The open book. Each is its own piece of screen, so switching never mixes two books' state.
 * While the row of open books is [floating] over it, the book's own buttons begin under the row.
 */
@Composable
private fun BookUnderRow(floating: Boolean, tab: OpenTab, container: AppContainer, toLibrary: () -> Unit) {
    val under = if (floating) TAB_STRIP_HEIGHT.dp else 0.dp
    CompositionLocalProvider(LocalFloatTop provides under) {
        key(tab.book) { OpenBook(tab, container, toLibrary) }
    }
}

@Composable
private fun OpenBook(tab: OpenTab, container: AppContainer, toLibrary: () -> Unit) {
    if (tab.format == BookFormat.EPUB) {
        EpubReader(tab.book, container, toLibrary)
    } else {
        PdfReader(tab.book, container, toLibrary)
    }
}

/** The row of open books sits under the status bar, so the screen below it must not leave room for it again. */
@Composable
private fun insetsTakenBy(tabs: OpenTabs): WindowInsets =
    if (tabs.tabs.isEmpty()) WindowInsets(0) else WindowInsets.statusBars

@Composable
private fun EpubReader(book: BookId, container: AppContainer, close: () -> Unit) {
    val reader = hiltViewModel<EpubReaderViewModel, EpubReaderViewModel.Factory>(key = book.value) {
        it.create(book.value)
    }
    val marks = hiltViewModel<EpubMarksViewModel, EpubMarksViewModel.Factory>(key = MARKS_KEY + book.value) {
        it.create(book.value)
    }
    val ink = hiltViewModel<EpubInkViewModel, EpubInkViewModel.Factory>(key = INK_KEY + book.value) {
        it.create(book.value)
    }
    EpubReaderScreen(reader, EpubTools(container.openEpub, marks, ink, shareThroughPickers(container)), close)
}

/**
 * Taking notes out, or bringing them in, asks the system for a place first. The request is
 * remembered until the reader has answered; a short message says how it went.
 */
@Composable
private fun shareThroughPickers(container: AppContainer): (NotesRequest) -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    var asked by remember { mutableStateOf<NotesRequest?>(null) }
    val answer: (Uri?) -> Unit = { place ->
        container.epubNotes.answered(asked, place?.toString()) { result ->
            Toast.makeText(context, result.message(resources), Toast.LENGTH_SHORT).show()
        }
        asked = null
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ANY_FILE), answer)
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), answer)
    return { request ->
        asked = request
        if (request is NotesRequest.Export) save.launch(request.fileName) else open.launch(arrayOf(ANY_FILE))
    }
}

@Composable
private fun PdfReader(book: BookId, container: AppContainer, close: () -> Unit) {
    val screen = screenShape()
    val reader = hiltViewModel<ReaderViewModel, ReaderViewModel.Factory>(key = book.value) {
        it.create(book.value, ReadingLayout.startingOn(screen))
    }
    val export = exportThroughPicker(container)
    val hand = container.restingHand
    val ink = container.wetInk
    val tools = ReaderTools(container.openPages, container::deskFor, export, ink, hand, container.pageChanges)
    ReaderScreen(reader, tools, close)
}

/**
 * Exporting asks the system where to put the copy. The request is remembered until the reader has
 * answered, then handed on; short messages say that the copy is being made and how it went.
 */
@Composable
private fun exportThroughPicker(container: AppContainer): (ExportRequest) -> Unit {
    val context = LocalContext.current
    var asked by remember { mutableStateOf<ExportRequest?>(null) }
    val telling = remember(container, context) {
        ExportTelling(container.exporter) { Toast.makeText(context, textOf(it), Toast.LENGTH_SHORT).show() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_MIME_TYPE)) { place ->
        telling.answered(asked, place?.toString())
        asked = null
    }
    return { request ->
        asked = request
        picker.launch(request.book.title + PDF_EXTENSION)
    }
}

/** The words for what the reader is told about an export. */
internal fun textOf(message: ExportMessage): Int = when (message) {
    ExportMessage.WORKING -> R.string.export_working
    ExportMessage.DONE -> R.string.export_done
    ExportMessage.DONE_UNSIGNED -> R.string.export_done_unsigned
    ExportMessage.FAILED -> R.string.export_failed
}

private const val PDF_MIME_TYPE = "application/pdf"
private const val PDF_EXTENSION = ".pdf"
private const val ANY_FILE = "*/*"
private const val MARKS_KEY = "marks-"
private const val INK_KEY = "ink:"
private val BOOK_MIME_TYPES = arrayOf(PDF_MIME_TYPE, "application/epub+zip")
