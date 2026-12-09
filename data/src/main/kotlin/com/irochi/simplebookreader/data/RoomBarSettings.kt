package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.reading.BarSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomBarSettings(private val dao: SettingDao) : BarSettings {
    /** Only putting them away is written down; anything else, nothing included, shows them. */
    override fun shown(): Flow<Boolean> = dao.valueOf(BARS).map { it != AWAY }

    override suspend fun save(shown: Boolean) = dao.upsert(SettingRow(BARS, if (shown) SHOWN else AWAY))

    private companion object {
        const val BARS = "bars"
        const val SHOWN = "shown"
        const val AWAY = "away"
    }
}
