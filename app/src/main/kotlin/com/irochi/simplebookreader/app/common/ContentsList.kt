package com.irochi.simplebookreader.app.common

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
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.TocEntry

/**
 * A book's table of contents. Nested entries are indented, the entry at [beingRead] is marked, and
 * choosing an entry that leads somewhere calls [onPick] with its target.
 */
@Composable
fun <T : Any> ContentsList(entries: List<TocEntry<T>>, beingRead: Int?, onPick: (T) -> Unit) {
    if (entries.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(listEdge())) { Text(stringResource(R.string.contents_empty)) }
        return
    }
    val proposed = LocalProposedLook.current
    LazyColumn {
        itemsIndexed(entries) { position, entry ->
            if (proposed) {
                Chapter(entry, position == beingRead, onPick)
                return@itemsIndexed
            }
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

/** A chapter as proposed: a row like any other that is chosen, the one being read on a filled ground. */
@Composable
private fun <T : Any> Chapter(entry: TocEntry<T>, beingRead: Boolean, onPick: (T) -> Unit) {
    val indented = Modifier.padding(start = (INDENT_DP * entry.depth).dp)
    ChoiceGround(beingRead, indented, onClick = { entry.target?.let(onPick) }) {
        val named = entry.title.ifBlank { stringResource(R.string.contents_untitled) }
        Text(named, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
    }
}

private const val INDENT_DP = 16
