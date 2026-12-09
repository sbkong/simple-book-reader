package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.Flow

/**
 * Whether the bars around an open book are on screen. The reader puts them away to see more of
 * the page, and they stay away, in every book and the next time the app is opened, until the
 * reader brings them back.
 */
interface BarSettings {
    /** The current choice, and every later change. They are shown until the reader chooses. */
    fun shown(): Flow<Boolean>

    suspend fun save(shown: Boolean)
}
