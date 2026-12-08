package com.irochi.simplebookreader.app

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.common.AppTheme
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.TabActions
import com.irochi.simplebookreader.app.common.TabStrip
import com.irochi.simplebookreader.app.common.ThemeChoice
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.NotesRequest
import com.irochi.simplebookreader.app.epub.message
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.library.LibraryScreen
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.library.ShelfActions
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.OpenTab
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ScreenShape
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A FragmentActivity because the EPUB engine shows its pages through a fragment. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ReaderApplication).container
        setContent {
            ThemedApp(container.storage.theme) {
                BarsMatching(LocalPaper.current)
                ReaderApp(container) { uri -> candidateFor(contentResolver, uri) }
            }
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

/** Shows [content] in the look the reader chose, which is the device's own until they choose. */
@Composable
private fun ThemedApp(settings: ThemeSettings, content: @Composable () -> Unit) {
    val theme by settings.theme().collectAsStateWithLifecycle(ReaderTheme.SYSTEM)
    val scope = rememberCoroutineScope()
    AppTheme(ThemeChoice(theme) { chosen -> scope.launch { settings.save(chosen) } }) {
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }
}

@Composable
private fun ReaderApp(container: AppContainer, candidateFor: (Uri) -> ImportCandidate) {
    val storage = container.storage
    var tabs by rememberSaveable(stateSaver = OpenTabsSaver) { mutableStateOf(OpenTabs()) }
    val library: LibraryViewModel = viewModel {
        val actions = LibraryActions(container.importBook, container.deleteBook, storage.folders, storage.history)
        LibraryViewModel(storage.library, actions)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) library.import(candidateFor(uri))
    }
    val toLibrary = { tabs = tabs.library() }
    val shown = tabs.shown
    Column {
        // The row of open books appears once a book has been opened.
        if (tabs.tabs.isNotEmpty()) {
            TabStrip(tabs, TabActions(toLibrary, { tabs = tabs.selected(it) }, { tabs = tabs.closed(it) }))
        }
        Box(Modifier.weight(1f).consumeWindowInsets(insetsTakenBy(tabs))) {
            when {
                shown == null -> LibraryScreen(
                    viewModel = library,
                    covers = container.covers,
                    shelf = ShelfActions(
                        onAdd = { picker.launch(BOOK_MIME_TYPES) },
                        onOpen = { book -> tabs = tabs.opened(OpenTab(book.id, book.format, book.title)) },
                        // A deleted book cannot stay open.
                        onDeleted = { book -> tabs = tabs.closed(book.id) },
                    ),
                )
                // Each open book is its own piece of screen, so switching never mixes two books' state.
                else -> key(shown.book) { OpenBook(shown, container, toLibrary) }
            }
        }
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

/** Keeps the open books across a rotation or the system reclaiming the app: id, format and title of each. */
internal val OpenTabsSaver = listSaver<OpenTabs, String>(
    save = { tabs ->
        listOf(tabs.current?.value.orEmpty()) + tabs.tabs.flatMap { listOf(it.book.value, it.format.name, it.title) }
    },
    restore = { saved ->
        val open = saved.drop(1).chunked(TAB_FIELDS).map { (id, format, title) ->
            OpenTab(BookId(id), BookFormat.valueOf(format), title)
        }
        OpenTabs(open, saved.first().takeIf { it.isNotEmpty() }?.let(::BookId))
    },
)

@Composable
private fun EpubReader(book: BookId, container: AppContainer, close: () -> Unit) {
    val storage = container.storage
    val reader: EpubReaderViewModel = viewModel(key = book.value) {
        EpubReaderViewModel(
            book,
            EpubStorage(storage.library, storage.epubLocations, storage.typography, storage.bookmarks),
        )
    }
    val marks: EpubMarksViewModel = viewModel(key = MARKS_KEY + book.value) {
        EpubMarksViewModel(book, storage.epubHighlights)
    }
    EpubReaderScreen(reader, EpubTools(container.openEpub, marks, shareThroughPickers(container)), close)
}

/**
 * Taking notes out, or bringing them in, asks the system for a place first. The request is
 * remembered until the reader has answered; a short message says how it went.
 */
@Composable
private fun shareThroughPickers(container: AppContainer): (NotesRequest) -> Unit {
    val context = LocalContext.current
    var asked by remember { mutableStateOf<NotesRequest?>(null) }
    val answer: (Uri?) -> Unit = { place ->
        container.epubNotes.answered(asked, place?.toString()) { result ->
            Toast.makeText(context, result.message(context.resources), Toast.LENGTH_SHORT).show()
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
    val storage = container.storage
    val screen = LocalConfiguration.current.let { ScreenShape(it.screenWidthDp, it.screenHeightDp) }
    val reader: ReaderViewModel = viewModel(key = book.value) {
        ReaderViewModel(
            book,
            ReaderStorage(
                storage.library,
                storage.readingPositions,
                storage.readingLayouts,
                storage.bookmarks,
                ReadingLayout.startingOn(screen),
            ),
        )
    }
    val tools = ReaderTools(container.openPages, container::deskFor, exportThroughPicker(container), container.wetInk)
    ReaderScreen(reader, tools, close)
}

/**
 * Exporting asks the system where to put the copy. The request is remembered until the reader has
 * answered, then handed to the exporter; a short message says how it went.
 */
@Composable
private fun exportThroughPicker(container: AppContainer): (Book, () -> Job) -> Unit {
    val context = LocalContext.current
    var asked by remember { mutableStateOf<ExportRequest?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_MIME_TYPE)) { place ->
        container.exporter.answered(asked, place?.toString()) { written ->
            Toast.makeText(context, exportMessage(written), Toast.LENGTH_SHORT).show()
        }
        asked = null
    }
    return { book, saveFirst ->
        asked = ExportRequest(book, saveFirst)
        picker.launch(book.title + PDF_EXTENSION)
    }
}

/** What to tell the reader once an export has finished. */
internal fun exportMessage(written: Boolean): Int = if (written) R.string.export_done else R.string.export_failed

private const val PDF_MIME_TYPE = "application/pdf"
private const val PDF_EXTENSION = ".pdf"
private const val TAB_FIELDS = 3
private const val ANY_FILE = "*/*"
private const val MARKS_KEY = "marks-"
private val BOOK_MIME_TYPES = arrayOf(PDF_MIME_TYPE, "application/epub+zip")
