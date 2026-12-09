package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.TurnEffectSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomTurnEffectSettings(private val dao: SettingDao) : TurnEffectSettings {
    override fun effect(): Flow<TurnEffect> = dao.valueOf(TURN).map(TurnEffect::named)

    override suspend fun save(effect: TurnEffect) = dao.upsert(SettingRow(TURN, effect.name))

    private companion object {
        const val TURN = "turn-effect"
    }
}
