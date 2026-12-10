package com.irochi.simplebookreader.app.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFormat

/** One book in the library. A ticked book has a frame and a tick in its corner. */
@Composable
internal fun BookCard(book: Book, covers: BookCovers, state: CardState) {
    val pick = stringResource(R.string.library_pick)
    val frame = if (state.picked) BorderStroke(FRAME.dp, MaterialTheme.colorScheme.primary) else null
    val card = Modifier
        .fillMaxWidth()
        .semantics { selected = state.picked }
        .combinedClickable(onLongClick = state.onLongPress, onLongClickLabel = pick, onClick = state.onTouch)
    Card(modifier = card, border = frame) {
        Column {
            Box {
                CoverImage(
                    cover = covers.locate(book.id),
                    title = book.title,
                    modifier = Modifier.fillMaxWidth().aspectRatio(COVER_ASPECT_RATIO),
                )
                if (state.picked) Tick(Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
            Column(Modifier.padding(12.dp)) {
                Text(
                    text = book.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(lengthOf(book), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** One book as a line of the list: a small cover, the title and what it is. A ticked book has a tick at the end. */
@Composable
internal fun BookLine(book: Book, covers: BookCovers, state: CardState) {
    val pick = stringResource(R.string.library_pick)
    val line = Modifier
        .fillMaxWidth()
        .semantics { selected = state.picked }
        .combinedClickable(onLongClick = state.onLongPress, onLongClickLabel = pick, onClick = state.onTouch)
        .testTag(LibraryTags.line(book.id))
        .padding(horizontal = 16.dp, vertical = 8.dp)
    Row(line, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverImage(covers.locate(book.id), book.title, Modifier.width(LINE_COVER.dp).aspectRatio(COVER_ASPECT_RATIO))
        Column(Modifier.weight(1f)) {
            val title = MaterialTheme.typography.titleMedium
            Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = title)
            Text(lengthOf(book), style = MaterialTheme.typography.bodySmall)
        }
        if (state.picked) Tick(Modifier)
    }
}

/** A PDF says how many pages it has. An EPUB has no fixed pages, so it only says what it is. */
@Composable
private fun lengthOf(book: Book): String = when (book.format) {
    BookFormat.PDF -> pluralStringResource(R.plurals.book_pages, book.pageCount.value, book.pageCount.value)
    BookFormat.EPUB -> stringResource(R.string.book_kind_epub)
}

@Composable
private fun Tick(modifier: Modifier) {
    Surface(modifier.size(TICK.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.padding(4.dp))
    }
}

private const val COVER_ASPECT_RATIO = 0.72f
private const val FRAME = 3
private const val TICK = 28
private const val LINE_COVER = 48
