package com.simplebookreader.app

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplebookreader.app.library.LibraryScreen
import com.simplebookreader.app.library.LibraryViewModel
import com.simplebookreader.app.reader.ReaderScreen
import com.simplebookreader.app.reader.ReaderViewModel
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ImportCandidate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ReaderApplication).container
        setContent {
            MaterialTheme { ReaderApp(container, ::candidateFor) }
        }
    }

    /** Names the picked file the way the picker showed it, so the library can tell what kind of book it is. */
    private fun candidateFor(uri: Uri): ImportCandidate {
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
        return ImportCandidate(name ?: uri.lastPathSegment.orEmpty(), uri.toString())
    }
}

@Composable
private fun ReaderApp(container: AppContainer, candidateFor: (Uri) -> ImportCandidate) {
    val storage = container.storage
    var openBookId by rememberSaveable { mutableStateOf<String?>(null) }
    val library: LibraryViewModel = viewModel { LibraryViewModel(storage.library, container.importBook) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) library.import(candidateFor(uri))
    }

    val open = openBookId
    if (open == null) {
        LibraryScreen(
            viewModel = library,
            files = storage.files,
            onAdd = { picker.launch(arrayOf(PDF_MIME_TYPE)) },
            onOpen = { openBookId = it.value },
        )
    } else {
        val reader: ReaderViewModel = viewModel(key = open) {
            ReaderViewModel(BookId(open), storage.library, storage.readingPositions)
        }
        ReaderScreen(reader, storage.files, onClose = { openBookId = null })
    }
}

private const val PDF_MIME_TYPE = "application/pdf"
