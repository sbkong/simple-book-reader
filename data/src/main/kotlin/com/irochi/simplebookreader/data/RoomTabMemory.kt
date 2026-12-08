package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.library.RememberedTabs
import com.irochi.simplebookreader.domain.library.TabMemory
import kotlinx.coroutines.flow.first

internal class RoomTabMemory(private val dao: SettingDao) : TabMemory {
    override suspend fun remembered(): RememberedTabs = RememberedTabs.decoded(dao.valueOf(TABS).first())

    override suspend fun remember(tabs: RememberedTabs) = dao.upsert(SettingRow(TABS, tabs.encoded()))

    private companion object {
        const val TABS = "tabs"
    }
}
