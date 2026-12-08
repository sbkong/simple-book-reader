package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.Flow

@JvmInline
value class FolderId(val value: String) {
    init {
        require(value.isNotBlank()) { "A folder id cannot be blank" }
    }
}

/** A named place in the library that books are put in. Folders are one level: none is inside another. */
data class Folder(val id: FolderId, val name: String, val createdAt: Long) {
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

/** What became of a name the reader typed for a folder. */
sealed interface FolderName {
    /** The name as it will be kept: without the spaces around it. */
    data class Usable(val name: String) : FolderName

    data object Blank : FolderName

    /** Another folder already has this name; capital letters do not make a name different. */
    data object Taken : FolderName
}

/**
 * Checks a name for a new folder, or for [renaming] an existing one (which may keep its own name).
 */
fun folderName(typed: String, existing: List<Folder>, renaming: FolderId? = null): FolderName {
    val name = typed.trim()
    val taken = existing.any { it.id != renaming && it.name.equals(name, ignoreCase = true) }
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

    /** Removes the folder. Its books stay in the library, in no folder. */
    suspend fun remove(id: FolderId)

    /** Puts the books in the folder, taking them out of whichever they were in; null means in no folder. */
    suspend fun move(books: Set<BookId>, to: FolderId?)
}
