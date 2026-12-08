package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.Flow

/** What pages and screens look like: light, dark, or the warm tone of old paper. */
enum class Paper { LIGHT, DARK, SEPIA }

/** The look the reader chose for the whole app. SYSTEM follows the device's light or dark setting. */
enum class ReaderTheme {
    SYSTEM,
    LIGHT,
    DARK,
    SEPIA,
    ;

    /** The look to use now, given whether the device is set to dark. */
    fun paper(systemIsDark: Boolean): Paper = when (this) {
        SYSTEM -> if (systemIsDark) Paper.DARK else Paper.LIGHT
        LIGHT -> Paper.LIGHT
        DARK -> Paper.DARK
        SEPIA -> Paper.SEPIA
    }
}

/** One look shared by the whole app. */
interface ThemeSettings {
    /** The current choice, and every later change. */
    fun theme(): Flow<ReaderTheme>

    suspend fun save(theme: ReaderTheme)
}
