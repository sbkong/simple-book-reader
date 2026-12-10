package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.common.TabActions
import com.irochi.simplebookreader.app.common.TabStrip
import com.irochi.simplebookreader.app.library.ShelfActions
import com.irochi.simplebookreader.app.reader.OpenKeys
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.OpenTab
import com.irochi.simplebookreader.domain.library.OpenTabs

/** The row of open books. It appears once a book has been opened. */
@Composable
internal fun OpenBooksRow(tabs: OpenTabs, keys: OpenKeys, change: (OpenTabs) -> Unit) {
    if (tabs.tabs.isEmpty()) return
    val actions = TabActions(
        onLibrary = { change(tabs.library()) },
        onSelect = { change(tabs.selected(it)) },
        onClose = { change(tabs.closing(it, keys)) },
    )
    TabStrip(tabs, actions)
}

/** What touching the library does to the open books. */
internal fun shelfActions(alter: ((OpenTabs) -> OpenTabs) -> Unit, keys: OpenKeys, onAdd: () -> Unit) =
    ShelfActions(
        onAdd = onAdd,
        onOpen = { book -> alter { it.opened(OpenTab(book.id, book.format, book.title)) } },
        // A deleted book cannot stay open. Several may be deleted at once, each closing its own tab.
        onDeleted = { book -> alter { it.closing(book.id, keys) } },
    )

/** Closes the book's tab. A protected book's password is forgotten with it. */
internal fun OpenTabs.closing(book: BookId, keys: OpenKeys): OpenTabs {
    keys.forget(book)
    return closed(book)
}
