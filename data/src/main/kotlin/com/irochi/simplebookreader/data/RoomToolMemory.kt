package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.annotation.ToolMemory
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.flow.first

/** One line is kept: the tool's name, then the book it was used in. */
internal class RoomToolMemory(private val dao: SettingDao) : ToolMemory {
    override suspend fun lastIn(book: BookId): String? {
        val kept = dao.valueOf(LAST_TOOL).first().orEmpty().split(BETWEEN, limit = 2)
        return kept.first().takeIf { kept.getOrNull(1) == book.value && it.isNotEmpty() }
    }

    override suspend fun keep(book: BookId, tool: String) =
        dao.upsert(SettingRow(LAST_TOOL, tool + BETWEEN + book.value))

    private companion object {
        const val LAST_TOOL = "last-tool"
        const val BETWEEN = "|"
    }
}
