package com.simplebookreader.app

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplebookreader.app.epub.EpubReaderScreen
import com.simplebookreader.app.epub.EpubReaderViewModel
import com.simplebookreader.app.epub.EpubStorage
import com.simplebookreader.app.library.LibraryScreen
import com.simplebookreader.app.library.LibraryViewModel
import com.simplebookreader.app.reader.ReaderScreen
import com.simplebookreader.app.reader.ReaderStorage
import com.simplebookreader.app.reader.ReaderTools
import com.simplebookreader.app.reader.ReaderViewModel
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ImportCandidate
import kotlinx.coroutines.Job

/** A FragmentActivity because the EPUB engine shows its pages through a fragment. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ReaderApplication).container
        setContent {
            MaterialTheme { ReaderApp(container) { uri -> candidateFor(contentResolver, uri) } }
        }
    }
}

@Composable
private fun ReaderApp(container: AppContainer, candidateFor: (Uri) -> ImportCandidate) {
    val storage = container.storage
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var openFormat by rememberSaveable { mutableStateOf(BookFormat.PDF) }
    val library: LibraryViewModel = viewModel { LibraryViewModel(storage.library, container.importBook) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) library.import(candidateFor(uri))
    }
    val close = { openId = null }

    val open = openId
    when {
        open == null -> LibraryScreen(
            viewModel = library,
            covers = container.covers,
            onAdd = { picker.launch(BOOK_MIME_TYPES) },
            onOpen = { book ->
                openFormat = book.format
                openId = book.id.value
            },
        )
        openFormat == BookFormat.EPUB -> EpubReader(BookId(open), container, close)
        else -> PdfReader(BookId(open), container, close)
    }
}

@Composable
private fun EpubReader(book: BookId, container: AppContainer, close: () -> Unit) {
    val storage = container.storage
    val reader: EpubReaderViewModel = viewModel(key = book.value) {
        EpubReaderViewModel(
            book,
            EpubStorage(storage.library, storage.epubLocations, storage.typography, storage.bookmarks),
        )
    }
    EpubReaderScreen(reader, container.openEpub, close)
}

@Composable
private fun PdfReader(book: BookId, container: AppContainer, close: () -> Unit) {
    val storage = container.storage
    val reader: ReaderViewModel = viewModel(key = book.value) {
        ReaderViewModel(
            book,
            ReaderStorage(storage.library, storage.readingPositions, storage.readingLayouts, storage.bookmarks),
        )
    }
    ReaderScreen(reader, ReaderTools(container.openPages, container::deskFor, exportThroughPicker(container)), close)
}

/**
 * Exporting asks the system where to put the copy. The request is remembered until the reader has
 * answered, then handed to the exporter; a short message says how it went.
 */
@Composable
private fun exportThroughPicker(container: AppContainer): (Book, () -> Job) -> Unit {
    val context = LocalContext.current
    var asked by remember { mutableStateOf<Pair<Book, () -> Job>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_MIME_TYPE)) { place ->
        val request = asked
        asked = null
        if (place != null && request != null) {
            container.exporter.export(request.first, place.toString(), request.second) { written ->
                Toast.makeText(context, exportMessage(written), Toast.LENGTH_SHORT).show()
            }
        }
    }
    return { book, saveFirst ->
        asked = book to saveFirst
        picker.launch(book.title + PDF_EXTENSION)
    }
}

/** What to tell the reader once an export has finished. */
internal fun exportMessage(written: Boolean): Int = if (written) R.string.export_done else R.string.export_failed

private const val PDF_MIME_TYPE = "application/pdf"
private const val PDF_EXTENSION = ".pdf"
private val BOOK_MIME_TYPES = arrayOf(PDF_MIME_TYPE, "application/epub+zip")
