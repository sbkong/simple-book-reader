package com.irochi.simplebookreader.app.common

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryScrollableTabRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace

/**
 * The side panel of an open book: one tab for each way of finding a place in it. The tabs are
 * named, or pictures where the reader has them so.
 */
@Composable
fun BookPanel(tabs: List<PanelTab>) {
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val row = TabsOf(tabs, chosen.coerceIn(tabs.indices)) { chosen = it }
    val asIcons = LocalPlacesChoice.current?.places?.tabsAsIcons == true
    if (asIcons) IconTabs(row) else NamedTabs(row)
    row.shown.content()
}

/** The tabs of the panel, the one shown, and how another is chosen. */
private class TabsOf(val tabs: List<PanelTab>, val at: Int, val onChoose: (Int) -> Unit) {
    val shown: PanelTab get() = tabs[at]
}

/** No tab is wider than its name needs; where they still do not all fit, the row shows there are more. */
@Composable
private fun NamedTabs(row: TabsOf) {
    val scroll = rememberScrollState()
    PrimaryScrollableTabRow(
        selectedTabIndex = row.at,
        modifier = Modifier.showingMoreToScroll(scroll).testTag(BookTags.PANEL_TABS),
        scrollState = scroll,
        edgePadding = 4.dp,
        minTabWidth = 0.dp,
    ) {
        row.tabs.forEachIndexed { position, tab ->
            Tab(
                selected = position == row.at,
                onClick = { row.onChoose(position) },
                text = { Text(stringResource(tab.label)) },
                modifier = Modifier.testTag(BookTags.panelTab(position)),
            )
        }
    }
}

/** Each tab a picture, the width of the panel shared evenly among them: all are in sight on the narrowest panel. */
@Composable
private fun IconTabs(row: TabsOf) {
    PrimaryTabRow(selectedTabIndex = row.at, modifier = Modifier.testTag(BookTags.PANEL_TABS)) {
        row.tabs.forEachIndexed { position, tab ->
            Tab(
                selected = position == row.at,
                onClick = { row.onChoose(position) },
                icon = { Icon(tab.icon, stringResource(tab.label)) },
                modifier = Modifier.testTag(BookTags.panelTab(position)),
            )
        }
    }
}

/** The reader's bookmarks from the front of the book to the back. Each can be gone to or deleted. */
@Composable
fun BookmarkList(
    bookmarks: List<Bookmark>,
    onPick: (Bookmark) -> Unit,
    onRemove: (Bookmark) -> Unit,
    /** The name of the chapter a bookmark is in, shown above its place when the book can tell. */
    chapterOf: (Bookmark) -> String? = { null },
) {
    if (bookmarks.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(listEdge())) { Text(stringResource(R.string.bookmarks_empty)) }
        return
    }
    val edge = listEdge()
    LazyColumn {
        items(bookmarks) { bookmark ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onPick(bookmark) }.padding(start = edge, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    chapterOf(bookmark)?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(placeOf(bookmark))
                }
                IconButton(onClick = { onRemove(bookmark) }) {
                    Icon(LineIcons.Delete, stringResource(R.string.bookmark_remove_from_list))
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
