package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.reading.QuickSettings
import com.irochi.simplebookreader.domain.reading.QuickSettingsKept
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomQuickSettings(private val dao: SettingDao) : QuickSettingsKept {
    override fun quick(): Flow<QuickSettings> = dao.valueOf(QUICK).map(QuickSettings::of)

    override suspend fun save(settings: QuickSettings) = dao.upsert(SettingRow(QUICK, settings.kept()))

    private companion object {
        const val QUICK = "quick-settings"
    }
}
