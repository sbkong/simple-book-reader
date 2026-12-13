package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.reading.Paper

/**
 * The row of open books across the top of the app, with the library first. The one on screen is
 * marked. Titles are spoken as "Open book: title" so they are not mistaken for the book's own title.
 */
@Composable
fun TabStrip(tabs: OpenTabs, actions: TabActions) {
    // On the dark look the row is black like the rest of the screen's frame, not lifted off it.
    Surface(tonalElevation = if (LocalPaper.current == Paper.DARK) 0.dp else 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(TAB_STRIP_HEIGHT.dp)
                .horizontalScroll(rememberScrollState())
                .testTag(BookTags.TAB_STRIP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val library = stringResource(R.string.tab_library)
            Tab(Modifier.testTag(BookTags.TAB_LIBRARY), library, chosen = tabs.shown == null, actions.onLibrary) {
                Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(ICON.dp))
            }
            tabs.tabs.forEach { tab ->
                val name = stringResource(R.string.tab_book, tab.title)
                val tag = Modifier.testTag(BookTags.TAB + tab.book.value)
                Tab(tag, name, chosen = tab == tabs.shown, { actions.onSelect(tab.book) }) {
                    Text(tab.title, Modifier.widthIn(max = TITLE.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CloseTab(tab.title, tab.book, actions.onClose)
            }
        }
    }
}

@Composable
private fun Tab(
    modifier: Modifier,
    description: String,
    chosen: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .padding(start = 6.dp)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                selected = chosen
            },
        shape = MaterialTheme.shapes.small,
        color = if (chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) { content() }
    }
}

@Composable
private fun CloseTab(title: String, book: BookId, onClose: (BookId) -> Unit) {
    Icon(
        imageVector = Icons.Filled.Close,
        contentDescription = stringResource(R.string.tab_close, title),
        modifier = Modifier
            .testTag(BookTags.TAB_CLOSE + book.value)
            .clickable { onClose(book) }
            .padding(6.dp)
            .size(ICON.dp),
    )
}

/** How tall the row of open books is. */
const val TAB_STRIP_HEIGHT = 44
private const val ICON = 18
private const val TITLE = 180
