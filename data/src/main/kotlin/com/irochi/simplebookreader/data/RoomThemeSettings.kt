package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomThemeSettings(private val dao: SettingDao) : ThemeSettings {
    /** Nothing saved yet, or a name a later version wrote that this one does not know, follows the device. */
    override fun theme(): Flow<ReaderTheme> = dao.valueOf(THEME).map { saved ->
        ReaderTheme.entries.firstOrNull { it.name == saved } ?: ReaderTheme.SYSTEM
    }

    override suspend fun save(theme: ReaderTheme) = dao.upsert(SettingRow(THEME, theme.name))

    private companion object {
        const val THEME = "theme"
    }
}
