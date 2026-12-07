package com.simplebookreader.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.simplebookreader.app.R
import com.simplebookreader.domain.reading.Bookmark
import com.simplebookreader.domain.reading.BookmarkPlace

/**
 * The side panel of an open book: its table of contents, the reader's bookmarks and, where the
 * book can be searched, a search.
 */
@Composable
fun BookPanel(
    contents: @Composable () -> Unit,
    bookmarks: @Composable () -> Unit,
    search: (@Composable () -> Unit)? = null,
) {
    var tab by rememberSaveable { mutableIntStateOf(CONTENTS_TAB) }
    PrimaryTabRow(selectedTabIndex = tab) {
        Tab(
            selected = tab == CONTENTS_TAB,
            onClick = { tab = CONTENTS_TAB },
            text = { Text(stringResource(R.string.book_contents)) },
        )
        Tab(
            selected = tab == BOOKMARKS_TAB,
            onClick = { tab = BOOKMARKS_TAB },
            text = { Text(stringResource(R.string.book_bookmarks)) },
        )
        if (search != null) {
            Tab(
                selected = tab == SEARCH_TAB,
                onClick = { tab = SEARCH_TAB },
                text = { Text(stringResource(R.string.book_search)) },
            )
        }
    }
    when {
        tab == SEARCH_TAB && search != null -> search()
        tab == BOOKMARKS_TAB -> bookmarks()
        else -> contents()
    }
}

/** The reader's bookmarks from the front of the book to the back. Each can be gone to or deleted. */
@Composable
fun BookmarkList(bookmarks: List<Bookmark>, onPick: (Bookmark) -> Unit, onRemove: (Bookmark) -> Unit) {
    if (bookmarks.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(28.dp)) { Text(stringResource(R.string.bookmarks_empty)) }
        return
    }
    LazyColumn {
        items(bookmarks) { bookmark ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onPick(bookmark) }.padding(start = 28.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(placeOf(bookmark), Modifier.weight(1f))
                IconButton(onClick = { onRemove(bookmark) }) {
                    Icon(Icons.Filled.Delete, stringResource(R.string.bookmark_remove_from_list))
                }
            }
        }
    }
}

/** A bookmark is named by where it is: a page number, or how far through an EPUB. */
@Composable
private fun placeOf(bookmark: Bookmark): String = when (val place = bookmark.place) {
    is BookmarkPlace.Page -> stringResource(R.string.book_page, place.page.pageNumber)
    is BookmarkPlace.Epub -> stringResource(R.string.epub_progress, place.location.percent)
}

private const val CONTENTS_TAB = 0
private const val BOOKMARKS_TAB = 1
private const val SEARCH_TAB = 2
