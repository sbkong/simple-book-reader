package com.irochi.simplebookreader.app.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.irochi.simplebookreader.app.common.Motion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers

/**
 * The books read most recently, latest first, as a row of small covers above the library. Each is
 * spoken as "Recently read: title" so it is not mistaken for the book's card below.
 */
@Composable
fun RecentBooks(books: List<Book>, covers: BookCovers, onOpen: (Book) -> Unit) {
    Column(Modifier.padding(bottom = 8.dp).testTag(LibraryTags.RECENT)) {
        Text(
            stringResource(R.string.library_recent),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(books, key = { it.id.value }) { book ->
                val name = stringResource(R.string.library_recent_book, book.title)
                Column(
                    Modifier
                        .width(COVER_WIDTH.dp)
                        .testTag(LibraryTags.recent(book.id))
                        .clickable { onOpen(book) }
                        .clearAndSetSemantics { contentDescription = name },
                ) {
                    val shape = Modifier.width(COVER_WIDTH.dp).aspectRatio(COVER_SHAPE).clip(RoundedCornerShape(8.dp))
                    CoverImage(covers.locate(book.id), book.title, shape)
                    Text(
                        text = book.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

private const val COVER_WIDTH = 88
private const val COVER_SHAPE = 0.72f

/**
 * What stands above the books and steps aside for a while: it goes out of sight and the books
 * move up into its room, and they make room again as it comes back. Nothing jumps.
 */
@Composable
internal fun SteppingAside(there: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = there,
        enter = fadeIn(Motion.appear) + expandVertically(Motion.move()),
        exit = fadeOut(Motion.vanish) + shrinkVertically(Motion.move()),
    ) { content() }
}
