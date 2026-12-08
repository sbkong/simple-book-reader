package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.Folders
import com.irochi.simplebookreader.domain.library.Shelving
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

internal class RoomFolders(private val dao: FolderDao) : Folders {
    override fun shelving(): Flow<Shelving> = combine(dao.folders(), dao.places()) { folders, places ->
        Shelving(
            folders = folders.map { Folder(FolderId(it.id), it.name, it.createdAt, it.parentId?.let(::FolderId)) },
            places = places.associate { BookId(it.bookId) to FolderId(it.folderId) },
        )
    }

    override suspend fun save(folder: Folder) =
        dao.upsert(FolderRow(folder.id.value, folder.name, folder.createdAt, folder.parent?.value))

    override suspend fun remove(id: FolderId) = dao.delete(id.value)

    override suspend fun move(books: Set<BookId>, to: FolderId?) {
        val ids = books.map { it.value }
        if (to == null) dao.takeOut(ids) else dao.put(ids.map { BookFolderRow(it, to.value) })
    }
}
