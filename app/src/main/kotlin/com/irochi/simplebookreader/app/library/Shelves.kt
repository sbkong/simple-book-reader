package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.FolderMove
import com.irochi.simplebookreader.domain.library.FolderName
import com.irochi.simplebookreader.domain.library.Folders
import com.irochi.simplebookreader.domain.library.NamePlace
import com.irochi.simplebookreader.domain.library.NoShelfMemory
import com.irochi.simplebookreader.domain.library.Shelf
import com.irochi.simplebookreader.domain.library.ShelfMemory
import com.irochi.simplebookreader.domain.library.Shelving
import com.irochi.simplebookreader.domain.library.folderName
import com.irochi.simplebookreader.domain.library.moveFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** How the library is arranged and which shelf the reader chose to look at. */
data class ShelvesState(val shelving: Shelving = Shelving(), val shelf: Shelf = Shelf.Everything) {
    /** The shelf on screen: the chosen one, or everything once its folder is gone. */
    val shown: Shelf get() = shelving.showing(shelf)

    /** The folder on screen, or null when every book is shown. */
    val folder: Folder? get() = shelving.folderOn(shown)
}

/** Gives each new folder its id and time. Tests pass fixed ones. */
class FolderStamp(
    val newId: () -> String = { UUID.randomUUID().toString() },
    val now: () -> Long = System::currentTimeMillis,
)

/** The library's folders: looking into one, making, renaming and removing them, and moving books. */
class Shelves(
    private val scope: CoroutineScope,
    private val folders: Folders,
    private val stamp: FolderStamp = FolderStamp(),
    private val memory: ShelfMemory = NoShelfMemory,
) {
    private val mutableState = MutableStateFlow(ShelvesState())
    val state: StateFlow<ShelvesState> = mutableState.asStateFlow()

    init {
        scope.launch { folders.shelving().collect { kept -> mutableState.update { it.copy(shelving = kept) } } }
        // The library opens on the shelf looked at last time. A folder gone meanwhile shows every book.
        scope.launch { memory.remembered().let { last -> mutableState.update { it.copy(shelf = last) } } }
    }

    fun show(shelf: Shelf) {
        mutableState.update { it.copy(shelf = shelf) }
        scope.launch { memory.remember(shelf) }
    }

    /**
     * Makes a folder with the name typed, when the name can be used; the answer says whether it
     * could. The folder is made inside the one on screen, or at the top when every book is shown.
     */
    fun create(typed: String): FolderName = createThen(typed) {}

    /** Makes a folder and puts the books in it. Nothing moves when the name cannot be used. */
    fun moveToNew(books: Set<BookId>, typed: String): FolderName = createThen(typed) { made -> move(books, made) }

    fun rename(folder: Folder, typed: String): FolderName {
        val place = NamePlace(parent = folder.parent, renaming = folder.id)
        val checked = folderName(typed, mutableState.value.shelving.folders, place)
        if (checked is FolderName.Usable) scope.launch { folders.save(folder.copy(name = checked.name)) }
        return checked
    }

    /**
     * Puts the folder inside another, or at the top when [into] is null, with everything inside
     * it. The answer says whether it could be done.
     */
    fun moveFolder(folder: Folder, into: FolderId?): FolderMove {
        val answer = mutableState.value.shelving.moveFolder(folder, into)
        if (answer is FolderMove.Allowed) scope.launch { folders.save(answer.moved) }
        return answer
    }

    /** Removes the folder and the folders inside it. Their books stay in the library. */
    fun remove(folder: Folder) {
        scope.launch { folders.remove(folder.id) }
    }

    /** Puts the books in the folder; null takes them out of whichever folder they were in. */
    fun move(books: Set<BookId>, to: FolderId?) {
        scope.launch { folders.move(books, to) }
    }

    private fun createThen(typed: String, then: (FolderId) -> Unit): FolderName {
        val inside = mutableState.value.folder?.id
        val checked = folderName(typed, mutableState.value.shelving.folders, NamePlace(parent = inside))
        if (checked is FolderName.Usable) {
            val folder = Folder(FolderId(stamp.newId()), checked.name, stamp.now(), inside)
            scope.launch {
                folders.save(folder)
                then(folder.id)
            }
        }
        return checked
    }
}
