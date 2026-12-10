package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.Flow

@JvmInline
value class FolderId(val value: String) {
    init {
        require(value.isNotBlank()) { "A folder id cannot be blank" }
    }
}

/**
 * A named place in the library that books are put in. A folder may be inside another one:
 * [parent] is the folder it is in, or null for a folder at the top.
 */
data class Folder(val id: FolderId, val name: String, val createdAt: Long, val parent: FolderId? = null) {
    init {
        require(name.isNotBlank()) { "A folder has a name" }
    }
}

/** The part of the library on screen: every book, or the books in one folder. */
sealed interface Shelf {
    data object Everything : Shelf

    data class InFolder(val id: FolderId) : Shelf
}

/**
 * How the library's books are arranged: the folders, oldest first, and which folder each book is
 * in. A book is in one folder or in none; every book is always on the shelf that shows everything.
 */
data class Shelving(val folders: List<Folder> = emptyList(), val places: Map<BookId, FolderId> = emptyMap()) {
    /** The books on [shelf], in the order they were given. */
    fun booksOn(shelf: Shelf, books: List<Book>): List<Book> = when (val shown = showing(shelf)) {
        Shelf.Everything -> books
        is Shelf.InFolder -> books.filter { places[it.id] == shown.id }
    }

    /** The shelf to show for [shelf]: itself, or everything when its folder is no longer there. */
    fun showing(shelf: Shelf): Shelf =
        if (shelf is Shelf.InFolder && folders.none { it.id == shelf.id }) Shelf.Everything else shelf

    /** The folder on [shelf], or null when the shelf shows everything. */
    fun folderOn(shelf: Shelf): Folder? =
        (shelf as? Shelf.InFolder)?.let { shown -> folders.firstOrNull { it.id == shown.id } }

    /** How many of [books] are in the folder. */
    fun countIn(folder: FolderId, books: List<Book>): Int = books.count { places[it.id] == folder }
}

/** A folder with where it sits among the others: how deep, and the names from the top down to it. */
data class FolderInTree(val folder: Folder, val depth: Int, val path: List<String>)

/**
 * Every folder, each followed at once by the folders inside it, oldest first at every level. A
 * folder whose parent is no longer there is shown at the top rather than lost.
 */
fun Shelving.tree(): List<FolderInTree> {
    val known = folders.map { it.id }.toSet()
    val inside = folders.sortedBy { it.createdAt }.groupBy { folder -> folder.parent?.takeIf { it in known } }
    fun under(parent: FolderId?, depth: Int, path: List<String>): List<FolderInTree> =
        inside[parent].orEmpty().flatMap { folder ->
            val here = FolderInTree(folder, depth, path + folder.name)
            listOf(here) + under(folder.id, depth + 1, here.path)
        }
    return under(parent = null, depth = 0, path = emptyList())
}

/** What became of a request to put a folder somewhere else. */
sealed interface FolderMove {
    /** [moved] is the folder as it should now be kept. */
    data class Allowed(val moved: Folder) : FolderMove

    /** A folder cannot go inside itself or inside a folder that is inside it. */
    data object IntoItself : FolderMove

    /** The place already has a folder with this name. */
    data object NameTaken : FolderMove
}

/** The folder itself and every folder inside it, however deep. */
fun Shelving.withEverythingInside(folder: FolderId): Set<FolderId> {
    val found = mutableSetOf(folder)
    var grew = true
    while (grew) grew = folders.any { it.parent in found && found.add(it.id) }
    return found
}

/** The folders [folder] could be put inside: every folder except itself and those inside it. */
fun Shelving.placesFor(folder: Folder): List<FolderInTree> {
    val own = withEverythingInside(folder.id)
    return tree().filterNot { it.folder.id in own }
}

/** Puts [folder] inside [into], or at the top when [into] is null. The folders and books inside it go with it. */
fun Shelving.moveFolder(folder: Folder, into: FolderId?): FolderMove {
    val name = folderName(folder.name, folders, NamePlace(parent = into, renaming = folder.id))
    return when {
        into != null && into in withEverythingInside(folder.id) -> FolderMove.IntoItself
        name is FolderName.Taken -> FolderMove.NameTaken
        else -> FolderMove.Allowed(folder.copy(parent = into))
    }
}

/** What became of a name the reader typed for a folder. */
sealed interface FolderName {
    /** The name as it will be kept: without the spaces around it. */
    data class Usable(val name: String) : FolderName

    data object Blank : FolderName

    /** Another folder in the same place already has this name; capital letters do not make a name different. */
    data object Taken : FolderName
}

/** Where a folder's name is being decided: inside [parent] (null for the top), and [renaming] which folder, if any. */
data class NamePlace(val parent: FolderId? = null, val renaming: FolderId? = null)

/**
 * Checks a name for a new folder, or for one being renamed (which may keep its own name). Two
 * folders may share a name when they are inside different folders.
 */
fun folderName(typed: String, existing: List<Folder>, place: NamePlace = NamePlace()): FolderName {
    val name = typed.trim()
    val beside = existing.filter { it.parent == place.parent && it.id != place.renaming }
    val taken = beside.any { it.name.equals(name, ignoreCase = true) }
    return when {
        name.isEmpty() -> FolderName.Blank
        taken -> FolderName.Taken
        else -> FolderName.Usable(name)
    }
}

/** Remembers the library's folders and which folder each book is in. */
interface Folders {
    /** The arrangement now, and every later change. */
    fun shelving(): Flow<Shelving>

    /** Adds the folder, or renames the one with the same id. */
    suspend fun save(folder: Folder)

    /** Removes the folder and every folder inside it. Their books stay in the library, in no folder. */
    suspend fun remove(id: FolderId)

    /** Puts the books in the folder, taking them out of whichever they were in; null means in no folder. */
    suspend fun move(books: Set<BookId>, to: FolderId?)
}

/** Remembers which shelf the reader was looking at, so the library opens on it again. */
interface ShelfMemory {
    /** The shelf looked at last time; every book when nothing was remembered. */
    suspend fun remembered(): Shelf

    suspend fun remember(shelf: Shelf)

    /** How the reader arranged the library last time; as it is before they choose when nothing was remembered. */
    suspend fun arrangement(): Arrangement = Arrangement()

    suspend fun remember(arrangement: Arrangement) = Unit
}

/** For where nothing needs remembering: the library always opens on every book. */
object NoShelfMemory : ShelfMemory {
    override suspend fun remembered(): Shelf = Shelf.Everything

    override suspend fun remember(shelf: Shelf) = Unit
}
