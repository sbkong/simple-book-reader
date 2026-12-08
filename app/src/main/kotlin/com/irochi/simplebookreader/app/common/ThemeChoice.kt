package com.irochi.simplebookreader.app.common

import com.irochi.simplebookreader.domain.reading.ReaderTheme

/** The look the reader chose for the app, and how to choose another. */
class ThemeChoice(val theme: ReaderTheme, val onChoose: (ReaderTheme) -> Unit)
