package com.simplebookreader.app.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplebookreader.app.R
import com.simplebookreader.app.reader.PdfPageImage
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFiles
import com.simplebookreader.domain.library.BookId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(viewModel: LibraryViewModel, files: BookFiles, onAdd: () -> Unit, onOpen: (BookId) -> Unit) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val noticeText = notice?.let { stringResource(it.message()) }
    LaunchedEffect(noticeText) {
        if (noticeText != null) {
            snackbars.showSnackbar(noticeText)
            viewModel.noticeShown()
        }
    }
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.library_title)) }) },
        snackbarHost = { SnackbarHost(snackbars) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, modifier = Modifier.testTag(LibraryTags.ADD)) {
                Icon(Icons.Filled.Add, stringResource(R.string.library_add))
            }
        },
    ) { padding ->
        if (books.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.library_empty))
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(books, key = { it.id.value }) { book -> BookCard(book, files) { onOpen(book.id) } }
            }
        }
    }
}

@Composable
private fun BookCard(book: Book, files: BookFiles, onOpen: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column {
            PdfPageImage(
                file = files.locate(book.id, book.format),
                page = PageIndex(0),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(COVER_ASPECT_RATIO),
            )
            Column(Modifier.padding(12.dp)) {
                Text(
                    text = book.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.book_pages, book.pageCount.value),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun ImportNotice.message(): Int = when (this) {
    ImportNotice.UNSUPPORTED -> R.string.import_unsupported
    ImportNotice.UNREADABLE -> R.string.import_unreadable
    ImportNotice.PASSWORD_PROTECTED -> R.string.import_password_protected
    ImportNotice.CORRUPTED -> R.string.import_corrupted
}

private const val COVER_ASPECT_RATIO = 0.72f
