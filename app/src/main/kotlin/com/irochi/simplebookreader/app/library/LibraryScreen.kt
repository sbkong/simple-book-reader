package com.irochi.simplebookreader.app.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers

/** What the reader does from the library: add a book, open one, and what follows a deletion. */
class ShelfActions(val onAdd: () -> Unit, val onOpen: (Book) -> Unit, val onDeleted: (Book) -> Unit = {})

/** Whether the card is ticked, and what a touch and a long press on it do. */
internal class CardState(val picked: Boolean, val onTouch: () -> Unit, val onLongPress: () -> Unit)

/**
 * The library: every book as a card, with the folders beside or above them. A long press on a book
 * starts picking books; while picking, a touch ticks or unticks a book and the bar at the top
 * offers to tick them all, move them to a folder or delete them.
 */
@Composable
fun LibraryScreen(viewModel: LibraryViewModel, covers: BookCovers, shelf: ShelfActions) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val picked by viewModel.picking.state.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.state.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf<FolderAsk?>(null) }
    val picking = viewModel.picking
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val coversRestored by viewModel.coversRestored.collectAsStateWithLifecycle()
    val open: (Book) -> Unit = { book ->
        viewModel.opened(book)
        shelf.onOpen(book)
    }
    val onShelf = shelves.shelving.booksOn(shelves.shown, books)
    val answers = FolderAnswers(viewModel.shelves, picking, picked.ids) { asking = it }
    val snackbars = remember { SnackbarHostState() }
    Notices(viewModel, snackbars)
    DuplicateQuestion(viewModel)
    PasswordQuestion(viewModel)
    DeleteQuestion(picking.asked(books, shelf.onDeleted))
    FolderQuestions(answers.questionFor(asking), shelves.shelving, answers)
    // Back leaves picking before it leaves the app.
    BackHandler(enabled = picked.picking, onBack = picking::clear)
    Scaffold(
        topBar = { LibraryTop(TopState(picked, shelves.folder, onShelf), answers) },
        snackbarHost = { SnackbarHost(snackbars) },
        floatingActionButton = { if (!picked.picking) AddButton(shelf.onAdd) },
    ) { padding ->
        val choices = shelfChoices(shelves, books, stringResource(R.string.folder_all))
        WithShelves(
            modifier = Modifier.padding(padding),
            choices = { sideways -> ShelfChips(choices, answers.choiceActions, sideways) },
        ) {
            // The recently read row belongs to the whole library, and steps aside while books are being picked.
            val above = recent.takeIf { it.isNotEmpty() && shelves.folder == null && !picked.picking }
            // Covers made just now are files the cards have not looked at, so the shelf starts over once.
            key(coversRestored) {
                Shelf(onShelf, emptyMessage(shelves), { above?.let { RecentBooks(it, covers, open) } }) { book ->
                    val touch = if (picked.picking) ({ picking.toggle(book) }) else ({ open(book) })
                    BookCard(book, covers, CardState(book.id in picked.ids, touch) { picking.toggle(book) })
                }
            }
        }
    }
}

/** What an empty shelf says: the library has no books yet, or this folder has none. */
private fun emptyMessage(shelves: ShelvesState): Int =
    if (shelves.folder == null) R.string.library_empty else R.string.folder_empty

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

/** Asked when the reader picks a PDF that opens only with a password. */
@Composable
private fun PasswordQuestion(viewModel: LibraryViewModel) {
    val asked by viewModel.password.collectAsStateWithLifecycle()
    asked?.let { PasswordDialog(it, viewModel::unlockWith, viewModel::dismissPassword) }
}

/** Asked before the ticked books are deleted. */
@Composable
private fun DeleteQuestion(asked: DeleteAsked?) {
    if (asked != null) DeleteDialog(asked.books, asked.onDelete, asked.onCancel)
}

@Composable
private fun AddButton(onAdd: () -> Unit) {
    FloatingActionButton(onClick = onAdd, modifier = Modifier.testTag(LibraryTags.ADD)) {
        Icon(Icons.Filled.Add, stringResource(R.string.library_add))
    }
}

/** The grid of books on the shelf, or a line saying there are none. */
@Composable
private fun Shelf(
    books: List<Book>,
    emptyMessage: Int,
    above: @Composable () -> Unit,
    card: @Composable (Book) -> Unit,
) {
    if (books.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(emptyMessage)) }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = ABOVE, span = { GridItemSpan(maxLineSpan) }) { above() }
            items(books, key = { it.id.value }) { card(it) }
        }
    }
}

private const val ABOVE = "above-the-books"

private fun ImportNotice.message(): Int = when (this) {
    ImportNotice.UNSUPPORTED -> R.string.import_unsupported
    ImportNotice.UNREADABLE -> R.string.import_unreadable
    ImportNotice.CORRUPTED -> R.string.import_corrupted
    ImportNotice.RIGHTS_PROTECTED -> R.string.import_rights_protected
}
