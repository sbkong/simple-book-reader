package com.simplebookreader.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ImportCandidate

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
    ReaderScreen(reader, ReaderTools(container.openPages, container::deskFor), close)
}

private val BOOK_MIME_TYPES = arrayOf("application/pdf", "application/epub+zip")
