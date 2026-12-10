package com.irochi.simplebookreader.app.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.ShelfLook

/**
 * What an empty shelf says: no title holds the words looked for, the library has no books yet, or
 * this folder has none.
 */
internal fun emptyMessage(shelves: ShelvesState, arranged: ArrangedState): Int = when {
    !arranged.sought.isNullOrBlank() -> R.string.library_none_found
    shelves.folder == null -> R.string.library_empty
    else -> R.string.folder_empty
}

/** The books on the shelf, what to say when there are none, and whether they are covers or lines. */
internal class Shown(val books: List<Book>, val emptyMessage: Int, val look: ShelfLook)

/** The books on the shelf, as covers side by side or as lines one under another, or a line saying there are none. */
@Composable
internal fun Shelf(shown: Shown, above: @Composable () -> Unit, book: @Composable (Book) -> Unit) {
    when {
        shown.books.isEmpty() -> EmptyShelf(shown.emptyMessage)
        shown.look == ShelfLook.LIST -> Lines(shown.books, above, book)
        else -> Covers(shown.books, above, book)
    }
}

@Composable
private fun EmptyShelf(message: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(message)) }
}

@Composable
private fun Covers(books: List<Book>, above: @Composable () -> Unit, card: @Composable (Book) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = ABOVE, span = { GridItemSpan(maxLineSpan) }) { above() }
        items(books, key = { it.id.value }) { card(it) }
    }
}

@Composable
private fun Lines(books: List<Book>, above: @Composable () -> Unit, line: @Composable (Book) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        item(key = ABOVE) { above() }
        items(books, key = { it.id.value }) { line(it) }
    }
}

private const val ABOVE = "above-the-books"
