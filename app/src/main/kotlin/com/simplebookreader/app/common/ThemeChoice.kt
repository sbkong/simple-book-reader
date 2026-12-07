package com.simplebookreader.app.common

import com.simplebookreader.domain.reading.ReaderTheme

/** The look the reader chose for the app, and how to choose another. */
class ThemeChoice(val theme: ReaderTheme, val onChoose: (ReaderTheme) -> Unit)
