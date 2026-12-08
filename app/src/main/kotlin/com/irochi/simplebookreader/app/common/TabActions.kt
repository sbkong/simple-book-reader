package com.irochi.simplebookreader.app.common

import com.irochi.simplebookreader.domain.library.BookId

/** What the reader can do with the row of open books. */
class TabActions(val onLibrary: () -> Unit, val onSelect: (BookId) -> Unit, val onClose: (BookId) -> Unit)
