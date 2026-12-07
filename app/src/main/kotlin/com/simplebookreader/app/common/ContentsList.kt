package com.simplebookreader.app.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simplebookreader.app.R
import com.simplebookreader.domain.reading.TocEntry

/**
 * A book's table of contents. Nested entries are indented, the entry at [beingRead] is marked, and
 * choosing an entry that leads somewhere calls [onPick] with its target.
 */
@Composable
fun <T : Any> ContentsList(entries: List<TocEntry<T>>, beingRead: Int?, onPick: (T) -> Unit) {
    Text(
        text = stringResource(R.string.book_contents),
        modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
        style = MaterialTheme.typography.titleMedium,
    )
    if (entries.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(28.dp)) { Text(stringResource(R.string.contents_empty)) }
        return
    }
    LazyColumn {
        itemsIndexed(entries) { position, entry ->
            NavigationDrawerItem(
                label = {
                    Text(
                        text = entry.title.ifBlank { stringResource(R.string.contents_untitled) },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                selected = position == beingRead,
                onClick = { entry.target?.let(onPick) },
                modifier = Modifier.padding(start = (12 + INDENT_DP * entry.depth).dp, end = 12.dp),
            )
        }
    }
}

private const val INDENT_DP = 16
