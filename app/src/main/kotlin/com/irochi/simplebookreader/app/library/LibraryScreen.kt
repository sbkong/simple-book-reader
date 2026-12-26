package com.irochi.simplebookreader.app.library

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import com.irochi.simplebookreader.app.common.presence
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.ShelfLook
import com.irochi.simplebookreader.domain.library.arranged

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
    val arranged by viewModel.arranging.state.collectAsStateWithLifecycle()
    val lastReads by viewModel.lastReads.collectAsStateWithLifecycle()
    val inFolder = shelves.shelving.booksOn(shelves.shown, books)
    val onShelf = arranged(inFolder, arranged.sought.orEmpty(), arranged.arrangement.order, lastReads)
    val arrange = Arrange(arranged, viewModel.arranging)
    val answers = FolderAnswers(viewModel.shelves, picking, picked.ids) { asking = it }
    val snackbars = remember { SnackbarHostState() }
    Notices(viewModel, snackbars)
    DuplicateQuestion(viewModel)
    PasswordQuestion(viewModel)
    DeleteQuestion(picking.asked(books, shelf.onDeleted))
    FolderQuestions(answers.questionFor(asking), shelves.shelving, answers)
    // Back leaves picking, and then looking for a title, before it leaves the app.
    BackHandler(enabled = arranged.searching, onBack = viewModel.arranging::stopSearching)
    BackHandler(enabled = picked.picking, onBack = picking::clear)
    Scaffold(
        topBar = { LibraryTop(TopState(picked, shelves.folder, onShelf), answers, arrange) },
        snackbarHost = { SnackbarHost(snackbars) },
        floatingActionButton = { AddWhile(!picked.picking, shelf.onAdd) },
    ) { padding ->
        val choices = shelfChoices(shelves, books, stringResource(R.string.folder_all))
        WithShelves(
            modifier = Modifier.padding(padding),
            choices = { sideways -> ShelfChips(choices, answers.choiceActions, sideways) },
        ) {
            // The recently read row belongs to the whole library, and steps aside while books are being picked.
            val quiet = !picked.picking && !arranged.searching
            val above = recent.isNotEmpty() && shelves.folder == null && quiet
            // Covers made just now are files the cards have not looked at, so the shelf starts over once.
            key(coversRestored) {
                val shown = Shown(onShelf, emptyMessage(shelves, arranged), arranged.arrangement.look)
                Shelf(shown, { SteppingAside(above) { RecentBooks(recent, covers, open) } }) { book ->
                    val touch = if (picked.picking) ({ picking.toggle(book) }) else ({ open(book) })
                    val state = CardState(book.id in picked.ids, touch) { picking.toggle(book) }
                    if (shown.look == ShelfLook.LIST) BookLine(book, covers, state) else BookCard(book, covers, state)
                }
            }
        }
    }
}

/** The button that adds a book, in sight while books are [added] and out of it while they are being picked. */
@Composable
private fun AddWhile(added: Boolean, onAdd: () -> Unit) {
    presence(added)?.let { seen -> Box(Modifier.alpha(seen)) { AddButton(onAdd) } }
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
        Icon(LineIcons.Add, stringResource(R.string.library_add))
    }
}

private fun ImportNotice.message(): Int = when (this) {
    ImportNotice.UNSUPPORTED -> R.string.import_unsupported
    ImportNotice.UNREADABLE -> R.string.import_unreadable
    ImportNotice.CORRUPTED -> R.string.import_corrupted
    ImportNotice.RIGHTS_PROTECTED -> R.string.import_rights_protected
}
