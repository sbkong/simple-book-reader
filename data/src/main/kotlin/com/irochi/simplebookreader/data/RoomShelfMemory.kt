package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.library.Arrangement
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.Shelf
import com.irochi.simplebookreader.domain.library.ShelfMemory
import kotlinx.coroutines.flow.first

/** The shelf is kept as its folder's id; nothing, or an empty text, means every book. */
internal class RoomShelfMemory(private val dao: SettingDao) : ShelfMemory {
    override suspend fun remembered(): Shelf {
        val folder = dao.valueOf(SHELF).first().orEmpty()
        return if (folder.isEmpty()) Shelf.Everything else Shelf.InFolder(FolderId(folder))
    }

    override suspend fun remember(shelf: Shelf) {
        val folder = (shelf as? Shelf.InFolder)?.id?.value.orEmpty()
        dao.upsert(SettingRow(SHELF, folder))
    }

    override suspend fun arrangement(): Arrangement = Arrangement.decoded(dao.valueOf(ARRANGEMENT).first())

    override suspend fun remember(arrangement: Arrangement) =
        dao.upsert(SettingRow(ARRANGEMENT, arrangement.encoded()))

    private companion object {
        const val SHELF = "shelf"
        const val ARRANGEMENT = "arrangement"
    }
}
