package com.irochi.simplebookreader.app.library

import androidx.compose.animation.Crossfade
import com.irochi.simplebookreader.app.common.Motion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.ThemeMenu
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.FolderMove
import com.irochi.simplebookreader.domain.library.tree
import com.irochi.simplebookreader.domain.library.FolderName
import com.irochi.simplebookreader.domain.library.Shelf
import com.irochi.simplebookreader.domain.library.Shelving
import com.irochi.simplebookreader.domain.library.placesFor

/** A question about folders that is open on the library screen. */
sealed interface FolderAsk {
    data object New : FolderAsk

    data class Rename(val folder: Folder) : FolderAsk

    data class Remove(val folder: Folder) : FolderAsk

    /** Where should the ticked books go? */
    data object Move : FolderAsk

    /** Where should this folder go? */
    data class MoveFolder(val folder: Folder) : FolderAsk

    /** The name of a new folder for the ticked books. */
    data object MoveToNew : FolderAsk
}

/** What the reader's answers about folders do. [ask] opens a question, or closes it with null. */
class FolderAnswers(
    private val shelves: Shelves,
    private val picking: BookPicking,
    private val picked: Set<BookId>,
    val ask: (FolderAsk?) -> Unit,
) {
    val choiceActions = ShelfChoiceActions(shelves::show) { ask(FolderAsk.New) }
    val moveActions = MoveActions(::moveTo, { ask(FolderAsk.MoveToNew) }, ::close)

    fun close() = ask(null)

    fun create(typed: String): FolderName = shelves.create(typed)

    fun rename(folder: Folder, typed: String): FolderName = shelves.rename(folder, typed)

    fun remove(folder: Folder) {
        shelves.remove(folder)
        close()
    }

    fun moveFolder(folder: Folder, into: FolderId?): FolderMove = shelves.moveFolder(folder, into)

    /** Moving the ticked books finishes picking. */
    fun moveTo(folder: FolderId?) {
        shelves.move(picked, folder)
        picking.clear()
        close()
    }

    fun moveToNew(typed: String): FolderName =
        shelves.moveToNew(picked, typed).also { if (it is FolderName.Usable) picking.clear() }

    fun stopPicking() = picking.clear()

    fun pickAll(books: List<Book>) = picking.pickAll(books)

    fun askToDelete() = picking.askToDelete()
}

/** A folder question as the screen shows it: one of three kinds of dialog. */
internal sealed interface FolderQuestion {
    class Name(val title: Int, val initial: String, val onSubmit: (String) -> FolderName) : FolderQuestion

    class Remove(val folder: Folder) : FolderQuestion

    data object Move : FolderQuestion

    class MoveFolder(val folder: Folder) : FolderQuestion
}

/** The dialog that puts [asking] to the reader, or null when nothing is being asked. */
internal fun FolderAnswers.questionFor(asking: FolderAsk?): FolderQuestion? = when (asking) {
    null -> null
    FolderAsk.New -> FolderQuestion.Name(R.string.folder_new, "", ::create)
    is FolderAsk.Rename -> FolderQuestion.Name(R.string.folder_rename, asking.folder.name) { rename(asking.folder, it) }
    is FolderAsk.Remove -> FolderQuestion.Remove(asking.folder)
    FolderAsk.Move -> FolderQuestion.Move
    is FolderAsk.MoveFolder -> FolderQuestion.MoveFolder(asking.folder)
    FolderAsk.MoveToNew -> FolderQuestion.Name(R.string.move_to_new, "", ::moveToNew)
}

/** Shows whichever folder question is open. */
@Composable
internal fun FolderQuestions(question: FolderQuestion?, shelving: Shelving, answers: FolderAnswers) {
    when (question) {
        null -> Unit
        is FolderQuestion.Name -> NameQuestion(question, answers)
        is FolderQuestion.Remove -> RemoveQuestion(question.folder, answers)
        FolderQuestion.Move -> MoveDialog(shelving.tree(), answers.moveActions)
        is FolderQuestion.MoveFolder -> MoveFolderQuestion(question.folder, shelving, answers)
    }
}

@Composable
private fun MoveFolderQuestion(folder: Folder, shelving: Shelving, answers: FolderAnswers) {
    MoveFolderDialog(folder, shelving.placesFor(folder), { answers.moveFolder(folder, it) }, answers::close)
}

@Composable
private fun NameQuestion(question: FolderQuestion.Name, answers: FolderAnswers) {
    FolderNameDialog(question.title, question.initial, question.onSubmit, answers::close)
}

@Composable
private fun RemoveQuestion(folder: Folder, answers: FolderAnswers) {
    RemoveFolderDialog(folder, { answers.remove(folder) }, answers::close)
}

/** Every shelf the reader can look at, with how many books each holds. */
internal fun shelfChoices(state: ShelvesState, books: List<Book>, allBooks: String): List<ShelfChoice> {
    val everything = ShelfChoice(
        path = listOf(allBooks),
        count = books.size,
        shelf = Shelf.Everything,
        chosen = state.shown == Shelf.Everything,
        tag = LibraryTags.ALL_BOOKS,
    )
    return listOf(everything) + state.shelving.tree().map { place ->
        val id = place.folder.id
        val shelf = Shelf.InFolder(id)
        ShelfChoice(place.path, state.shelving.countIn(id, books), shelf, state.shown == shelf, LibraryTags.folder(id))
    }
}

/** What decides which bar is at the top: ticked books, the folder on screen, and the books on the shelf. */
internal class TopState(val picked: Picked, val folder: Folder?, val onShelf: List<Book>)

@Composable
internal fun LibraryTop(top: TopState, answers: FolderAnswers, arrange: Arrange) {
    // One bar goes out of sight as the other comes into it.
    Crossfade(barFor(top, arrange), animationSpec = Motion.appear, label = "library top") { shown ->
        when (shown) {
            TopBar.PICKING -> PickingBar(top, answers)
            TopBar.SEARCH -> SearchBar(arrange)
            TopBar.FOLDER -> top.folder?.let { FolderBar(it, answers, arrange) }
            TopBar.LIBRARY -> LibraryBar(arrange)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBar(arrange: Arrange) {
    TopAppBar(
        title = { Text(stringResource(R.string.library_title)) },
        actions = {
            ArrangeButtons(arrange)
            ThemeMenu()
        },
    )
}

/** The bar while a folder is on screen: its name, and renaming or removing it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderBar(folder: Folder, answers: FolderAnswers, arrange: Arrange) {
    TopAppBar(
        title = { Text(folder.name) },
        actions = {
            TextButton({ answers.ask(FolderAsk.MoveFolder(folder)) }, Modifier.testTag(LibraryTags.MOVE_FOLDER)) {
                Text(stringResource(R.string.library_move_picked))
            }
            IconButton({ answers.ask(FolderAsk.Rename(folder)) }, Modifier.testTag(LibraryTags.RENAME_FOLDER)) {
                Icon(LineIcons.Edit, stringResource(R.string.folder_rename))
            }
            IconButton({ answers.ask(FolderAsk.Remove(folder)) }, Modifier.testTag(LibraryTags.REMOVE_FOLDER)) {
                Icon(LineIcons.Delete, stringResource(R.string.folder_remove))
            }
            ArrangeButtons(arrange)
            ThemeMenu()
        },
    )
}

/** Replaces the bar while books are being picked: how many, a way out, tick all, move and delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickingBar(top: TopState, answers: FolderAnswers) {
    val count = top.picked.ids.size
    TopAppBar(
        title = { Text(pluralStringResource(R.plurals.library_picked, count, count)) },
        navigationIcon = {
            IconButton(onClick = answers::stopPicking, modifier = Modifier.testTag(LibraryTags.STOP_PICKING)) {
                Icon(LineIcons.Close, stringResource(R.string.library_stop_picking))
            }
        },
        actions = {
            TextButton({ answers.pickAll(top.onShelf) }, Modifier.testTag(LibraryTags.PICK_ALL)) {
                Text(stringResource(R.string.library_pick_all))
            }
            TextButton({ answers.ask(FolderAsk.Move) }, Modifier.testTag(LibraryTags.MOVE_PICKED)) {
                Text(stringResource(R.string.library_move_picked))
            }
            IconButton(onClick = answers::askToDelete, modifier = Modifier.testTag(LibraryTags.DELETE_PICKED)) {
                Icon(LineIcons.Delete, stringResource(R.string.library_delete_picked))
            }
        },
    )
}
