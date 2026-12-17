package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.reading.PanelPlaces
import com.irochi.simplebookreader.domain.reading.PanelPlacesKept
import com.irochi.simplebookreader.domain.reading.LayoutDefault
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.kept
import com.irochi.simplebookreader.domain.reading.layoutKept
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomPanelPlaces(private val dao: SettingDao) : PanelPlacesKept {
    override fun places(): Flow<PanelPlaces> = dao.valueOf(PLACES).map(PanelPlaces::of)

    override suspend fun save(places: PanelPlaces) = dao.upsert(SettingRow(PLACES, places.kept()))

    private companion object {
        const val PLACES = "panel-places"
    }
}

internal class RoomLayoutDefault(private val dao: SettingDao) : LayoutDefault {
    override fun layout(): Flow<ReadingLayout?> = dao.valueOf(LAYOUT).map(::layoutKept)

    override suspend fun save(layout: ReadingLayout) = dao.upsert(SettingRow(LAYOUT, layout.kept()))

    private companion object {
        const val LAYOUT = "default-layout"
    }
}
