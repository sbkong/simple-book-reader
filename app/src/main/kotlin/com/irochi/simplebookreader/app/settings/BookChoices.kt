package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalMarkingChanged
import com.irochi.simplebookreader.app.common.Tokens
import com.irochi.simplebookreader.app.library.CoverImage
import com.irochi.simplebookreader.app.reader.LayoutChoice
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers

/** The covers of the library's books, for the settings to show whose they are. Null where there are none. */
val LocalBookCovers = staticCompositionLocalOf<BookCovers?> { null }

/**
 * Whether what is a book's own was [changed] from how books come, and what has it as they come
 * again: the book's layout goes back to the one for all books.
 */
internal class AsItComes(val changed: Boolean, val onReset: () -> Unit)

/** A book's own layout taken back to the one for all books. */
internal fun asItComes(layout: LayoutChoice) = AsItComes(layout.changed) { layout.choices.lookLike(layout.comes) }

/**
 * The settings that are the book's own, and nothing else: which book, what has them as books
 * come again, and under that how the book is laid out. What is not as books come is marked.
 */
@Composable
internal fun BookChoices(book: Book) {
    val layout = LocalLayoutChoice.current ?: return
    BookHead(book, asItComes(layout))
    // The line under the book's name keeps from the first row as any line keeps from a row.
    HorizontalDivider()
    CompositionLocalProvider(LocalMarkingChanged provides true) {
        val rows = Modifier.verticalScroll(rememberScrollState()).padding(top = Tokens.LINE_GAP.dp, bottom = 8.dp)
        Column(rows) { LayoutRows() }
    }
}

/** Whose settings these are, by its cover and its name, and beside that what takes them back. */
@Composable
private fun BookHead(book: Book, comes: AsItComes) {
    val edges = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
    Row(edges.testTag(BookTags.SETTINGS_BOOK), verticalAlignment = Alignment.CenterVertically) {
        LocalBookCovers.current?.let { covers ->
            val cover = Modifier.width(COVER.dp).aspectRatio(COVER_SHAPE).clip(MaterialTheme.shapes.extraSmall)
            CoverImage(covers.locate(book.id), book.title, cover)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            val named = MaterialTheme.typography.titleMedium
            Text(book.title, style = named, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val faint = MaterialTheme.colorScheme.onSurfaceVariant
            Text(stringResource(R.string.view_for_book), style = MaterialTheme.typography.bodySmall, color = faint)
        }
        TextButton(comes.onReset, Modifier.testTag(BookTags.SETTINGS_RESET), enabled = comes.changed) {
            Text(stringResource(R.string.settings_reset))
        }
    }
}

private const val COVER = 40
private const val COVER_SHAPE = 0.72f
