package com.irochi.simplebookreader.app.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.ThemeMenu
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers

/** What the reader does from the library: add a book, open one, and what follows a deletion. */
class ShelfActions(val onAdd: () -> Unit, val onOpen: (Book) -> Unit, val onDeleted: (Book) -> Unit = {})

/** Whether the card is ticked, and what a touch and a long press on it do. */
internal class CardState(val picked: Boolean, val onTouch: () -> Unit, val onLongPress: () -> Unit)

/**
 * The library: every book as a card. A long press on a book starts picking books; while picking,
 * a touch ticks or unticks a book and the bar at the top offers to delete the ticked ones.
 */
@Composable
fun LibraryScreen(viewModel: LibraryViewModel, covers: BookCovers, shelf: ShelfActions) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val picked by viewModel.picking.state.collectAsStateWithLifecycle()
    val picking = viewModel.picking
    val snackbars = remember { SnackbarHostState() }
    Notices(viewModel, snackbars)
    DuplicateQuestion(viewModel)
    DeleteQuestion(picking.asked(books, shelf.onDeleted))
    // Back leaves picking before it leaves the app.
    BackHandler(enabled = picked.picking, onBack = picking::clear)
    Scaffold(
        topBar = { if (picked.picking) PickingBar(picked.ids.size, picking) else LibraryBar() },
        snackbarHost = { SnackbarHost(snackbars) },
        floatingActionButton = { if (!picked.picking) AddButton(shelf.onAdd) },
    ) { padding ->
        Shelf(books, padding) { book ->
            val touch = if (picked.picking) ({ picking.toggle(book) }) else ({ shelf.onOpen(book) })
            BookCard(book, covers, CardState(book.id in picked.ids, touch) { picking.toggle(book) })
        }
    }
}

/** Short messages about an import that added nothing. */
@Composable
private fun Notices(viewModel: LibraryViewModel, snackbars: SnackbarHostState) {
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val noticeText = notice?.let { stringResource(it.message()) }
    LaunchedEffect(noticeText) {
        if (noticeText != null) {
            snackbars.showSnackbar(noticeText)
            viewModel.noticeShown()
        }
    }
}

/** Asked when the reader picks a file the library already has. */
@Composable
private fun DuplicateQuestion(viewModel: LibraryViewModel) {
    val duplicate by viewModel.duplicate.collectAsStateWithLifecycle()
    duplicate?.let { DuplicateDialog(it, viewModel::addDuplicateAs, viewModel::dismissDuplicate) }
}

/** Asked before the ticked books are deleted. */
@Composable
private fun DeleteQuestion(asked: DeleteAsked?) {
    if (asked != null) DeleteDialog(asked.books, asked.onDelete, asked.onCancel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBar() {
    TopAppBar(title = { Text(stringResource(R.string.library_title)) }, actions = { ThemeMenu() })
}

/** Replaces the library's bar while books are being picked: how many, a way out, and delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickingBar(count: Int, picking: BookPicking) {
    TopAppBar(
        title = { Text(pluralStringResource(R.plurals.library_picked, count, count)) },
        navigationIcon = {
            IconButton(onClick = picking::clear, modifier = Modifier.testTag(LibraryTags.STOP_PICKING)) {
                Icon(Icons.Filled.Close, stringResource(R.string.library_stop_picking))
            }
        },
        actions = {
            IconButton(onClick = picking::askToDelete, modifier = Modifier.testTag(LibraryTags.DELETE_PICKED)) {
                Icon(Icons.Filled.Delete, stringResource(R.string.library_delete_picked))
            }
        },
    )
}

@Composable
private fun AddButton(onAdd: () -> Unit) {
    FloatingActionButton(onClick = onAdd, modifier = Modifier.testTag(LibraryTags.ADD)) {
        Icon(Icons.Filled.Add, stringResource(R.string.library_add))
    }
}

/** The grid of books, or a line saying there are none. */
@Composable
private fun Shelf(books: List<Book>, padding: PaddingValues, card: @Composable (Book) -> Unit) {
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
            items(books, key = { it.id.value }) { card(it) }
        }
    }
}

private fun ImportNotice.message(): Int = when (this) {
    ImportNotice.UNSUPPORTED -> R.string.import_unsupported
    ImportNotice.UNREADABLE -> R.string.import_unreadable
    ImportNotice.PASSWORD_PROTECTED -> R.string.import_password_protected
    ImportNotice.CORRUPTED -> R.string.import_corrupted
}
