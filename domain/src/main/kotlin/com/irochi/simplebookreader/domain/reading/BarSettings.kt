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

    /**
     * Whether the device's own bars are put away too: the clock and notices along the top and the
     * buttons along the bottom, so that the app has the whole screen. Off until the reader chooses.
     */
    fun fullScreen(): Flow<Boolean>

    suspend fun saveFullScreen(on: Boolean)
}
