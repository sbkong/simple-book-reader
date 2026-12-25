package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.reading.BarSettings
import com.irochi.simplebookreader.domain.reading.BarStrengths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomBarSettings(private val dao: SettingDao) : BarSettings {
    /** Only putting them away is written down; anything else, nothing included, shows them. */
    override fun shown(): Flow<Boolean> = dao.valueOf(BARS).map { it != AWAY }

    override suspend fun save(shown: Boolean) = dao.upsert(SettingRow(BARS, if (shown) SHOWN else AWAY))

    /** Only switching it on is taken for on. */
    override fun fullScreen(): Flow<Boolean> = dao.valueOf(FULL_SCREEN).map { it == ON }

    override suspend fun saveFullScreen(on: Boolean) = dao.upsert(SettingRow(FULL_SCREEN, if (on) ON else OFF))

    /** Only putting it away is written down. */
    override fun openBooks(): Flow<Boolean> = dao.valueOf(OPEN_BOOKS).map { it != AWAY }

    override suspend fun saveOpenBooks(shown: Boolean) =
        dao.upsert(SettingRow(OPEN_BOOKS, if (shown) SHOWN else AWAY))

    override fun strengths(): Flow<BarStrengths> = dao.valueOf(STRENGTH).map(BarStrengths::of)

    override suspend fun saveStrengths(strengths: BarStrengths) =
        dao.upsert(SettingRow(STRENGTH, strengths.written()))

    private companion object {
        const val STRENGTH = "bar-strength"
        const val BARS = "bars"
        const val SHOWN = "shown"
        const val AWAY = "away"
        const val FULL_SCREEN = "full-screen"
        const val OPEN_BOOKS = "open-books"
        const val ON = "on"
        const val OFF = "off"
    }
}
