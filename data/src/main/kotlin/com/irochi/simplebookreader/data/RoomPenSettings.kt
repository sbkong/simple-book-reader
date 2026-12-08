package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomPenSettings(private val dao: SettingDao) : PenSettings {
    override fun pens(): Flow<Pens> = dao.valueOf(PENS).map(Pens::decoded)

    override suspend fun save(pens: Pens) = dao.upsert(SettingRow(PENS, pens.encoded()))

    private companion object {
        const val PENS = "pens"
    }
}
