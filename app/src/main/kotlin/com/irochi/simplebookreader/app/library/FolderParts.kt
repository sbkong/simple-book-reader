package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.FolderInTree
import com.irochi.simplebookreader.domain.library.FolderMove
import com.irochi.simplebookreader.domain.library.FolderName
import com.irochi.simplebookreader.domain.library.Shelf

/**
 * One choice among the shelves: the shelf it shows, how many books it holds, and where it sits.
 * [path] is the names from the top down to it; [depth] is how many folders it is inside.
 */
class ShelfChoice(val path: List<String>, val count: Int, val shelf: Shelf, val chosen: Boolean, val tag: String) {
    val depth: Int get() = path.size - 1

    /** In a column the folders are stepped in under their parents, so the name alone is enough. */
    val nameWithCount: String get() = "${path.last()} ($count)"

    /** In a row there is no stepping in, so the whole way down is spelled out. */
    val pathWithCount: String get() = "${path.joinToString(PATH_SEPARATOR)} ($count)"
}

/** What the row or column of shelves can do. */
class ShelfChoiceActions(val onShow: (Shelf) -> Unit, val onNewFolder: () -> Unit)

/**
 * Puts the shelves beside the books where there is room for an open book (a tablet held sideways)
 * and above them anywhere else.
 */
@Composable
fun WithShelves(modifier: Modifier, choices: @Composable (sideways: Boolean) -> Unit, books: @Composable () -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= WIDE.dp) {
            Row {
                Column(Modifier.width(RAIL.dp).verticalScroll(rememberScrollState()).padding(12.dp)) { choices(false) }
                books()
            }
        } else {
            Column {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                    choices(true)
                }
                books()
            }
        }
    }
}

/** Every shelf as a chip: all books, a chip that makes a new folder, then each folder. */
@Composable
fun ShelfChips(choices: List<ShelfChoice>, actions: ShelfChoiceActions, sideways: Boolean) {
    val gap = if (sideways) Modifier.padding(end = 8.dp) else Modifier
    choices.forEachIndexed { position, choice ->
        val place = if (sideways) gap else Modifier.padding(start = (choice.depth * STEP_IN).dp)
        FilterChip(
            selected = choice.chosen,
            onClick = { actions.onShow(choice.shelf) },
            label = { Text(if (sideways) choice.pathWithCount else choice.nameWithCount) },
            modifier = place.testTag(choice.tag),
        )
        // Right after "all books", where it stays in sight however many folders there are.
        if (position == ALL_BOOKS) NewFolderChip(actions.onNewFolder, gap)
    }
}

@Composable
private fun NewFolderChip(onNewFolder: () -> Unit, modifier: Modifier) {
    AssistChip(
        onClick = onNewFolder,
        label = { Text(stringResource(R.string.folder_new)) },
        modifier = modifier.testTag(LibraryTags.NEW_FOLDER),
    )
}

private const val ALL_BOOKS = 0

/**
 * Asks for a folder's name. [onSubmit] says whether the name could be used; when it could not, the
 * reason is shown and the dialog stays.
 */
@Composable
fun FolderNameDialog(title: Int, initial: String, onSubmit: (String) -> FolderName, onDone: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    var problem by remember { mutableStateOf<FolderName?>(null) }
    AlertDialog(
        onDismissRequest = onDone,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.testTag(LibraryTags.FOLDER_NAME),
                label = { Text(stringResource(R.string.folder_name)) },
                supportingText = { problemOf(problem)?.let { Text(stringResource(it)) } },
                isError = problem != null,
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val answer = onSubmit(name)
                    if (answer is FolderName.Usable) onDone() else problem = answer
                },
            ) { Text(stringResource(R.string.folder_save)) }
        },
        dismissButton = { TextButton(onDone) { Text(stringResource(R.string.duplicate_cancel)) } },
    )
}

/** Why a typed folder name cannot be used, as a message; null when there is nothing to say. */
internal fun problemOf(answer: FolderName?): Int? = when (answer) {
    FolderName.Blank -> R.string.folder_name_blank
    FolderName.Taken -> R.string.folder_name_taken
    else -> null
}

/** Asks before removing a folder, and says its books stay. */
@Composable
fun RemoveFolderDialog(folder: Folder, onRemove: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(R.string.folder_remove_title, folder.name)) },
        text = { Text(stringResource(R.string.folder_remove_message)) },
        confirmButton = { TextButton(onRemove) { Text(stringResource(R.string.folder_remove_confirm)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.duplicate_cancel)) } },
    )
}

/** What choosing a destination for the ticked books does. */
class MoveActions(val onMove: (FolderId?) -> Unit, val onNewFolder: () -> Unit, val onCancel: () -> Unit)

/** Asks where the ticked books should go: out of their folder, into one of the folders, or into a new one. */
@Composable
fun MoveDialog(folders: List<FolderInTree>, actions: MoveActions) {
    AlertDialog(
        onDismissRequest = actions.onCancel,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(R.string.move_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Destination(stringResource(R.string.move_out), LibraryTags.MOVE_OUT) { actions.onMove(null) }
                folders.forEach { place ->
                    val id = place.folder.id
                    Destination(place.path.joinToString(PATH_SEPARATOR), LibraryTags.moveTo(id)) { actions.onMove(id) }
                }
                HorizontalDivider()
                Destination(stringResource(R.string.move_to_new), LibraryTags.MOVE_TO_NEW, actions.onNewFolder)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(actions.onCancel) { Text(stringResource(R.string.duplicate_cancel)) } },
    )
}

/**
 * Asks where a folder should go: to the top, or inside one of [places]. [onMove] says whether it
 * could be done; when it could not, the reason is shown and the dialog stays.
 */
@Composable
fun MoveFolderDialog(
    folder: Folder,
    places: List<FolderInTree>,
    onMove: (FolderId?) -> FolderMove,
    onDone: () -> Unit,
) {
    var problem by remember { mutableStateOf<FolderMove?>(null) }
    val tryMove: (FolderId?) -> Unit = { into ->
        val answer = onMove(into)
        if (answer is FolderMove.Allowed) onDone() else problem = answer
    }
    AlertDialog(
        onDismissRequest = onDone,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(R.string.folder_move_title, folder.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                moveProblemOf(problem)?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                Destination(stringResource(R.string.folder_move_top), LibraryTags.MOVE_OUT) { tryMove(null) }
                places.forEach { place ->
                    val id = place.folder.id
                    Destination(place.path.joinToString(PATH_SEPARATOR), LibraryTags.moveTo(id)) { tryMove(id) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDone) { Text(stringResource(R.string.duplicate_cancel)) } },
    )
}

/** Why a folder could not be moved, as a message; null when there is nothing to say. */
internal fun moveProblemOf(answer: FolderMove?): Int? = when (answer) {
    FolderMove.NameTaken -> R.string.folder_move_name_taken
    FolderMove.IntoItself -> R.string.folder_move_into_itself
    else -> null
}

@Composable
private fun Destination(name: String, tag: String, onPick: () -> Unit) {
    Text(
        text = name,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onPick).padding(vertical = 12.dp).testTag(tag),
    )
}

private const val WIDE = 840
private const val STEP_IN = 16
internal const val PATH_SEPARATOR = " › "
private const val RAIL = 220
