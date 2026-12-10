package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.NoteDialog
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation

/**
 * One line of the annotation list: what it is, and what deleting it does. A note can also be
 * given other words with [onRewrite]; for anything else that is null.
 */
class ListedAnnotation(
    val annotation: PageAnnotation,
    val onDelete: () -> Unit,
    val onRewrite: ((String) -> Unit)? = null,
)

/** What the list needs to know about the book's annotations and what can be done with them. */
class AnnotationListing(
    /** The annotations that were inside the book's file all along and are still shown. */
    val inFile: List<SavedAnnotation>,
    /** What the reader has drawn. */
    val drawn: List<PageAnnotation>,
    /** Erases one of the file's own; with a second one, that one takes its place. */
    val onErase: (SavedAnnotation, PageAnnotation?) -> Unit,
    /** Drops one the reader drew; with a second one, that one takes its place. */
    val onDiscard: (PageAnnotation, PageAnnotation?) -> Unit,
) {
    /** Everything in the book from front to back; on a page, the file's own come before the reader's. */
    fun lines(): List<ListedAnnotation> =
        (
            inFile.map { listed(it.annotation) { other -> onErase(it, other) } } +
                drawn.map { listed(it) { other -> onDiscard(it, other) } }
            ).sortedBy { it.annotation.page.value }

    /**
     * [change] removes the annotation when given nothing, and puts another in its place when given
     * one. A note is rewritten that way: one with the new words takes the old one's place in the
     * same spot, as a single step to undo.
     */
    private fun listed(annotation: PageAnnotation, change: (PageAnnotation?) -> Unit): ListedAnnotation {
        val note = annotation as? PageAnnotation.Note
        val rewrite = note?.let { old -> { words: String -> if (words != old.text) change(old.copy(text = words)) } }
        return ListedAnnotation(annotation, { change(null) }, rewrite)
    }
}

/** Every pen line, highlight and note in the book. Choosing one calls [onPick]; each can be deleted. */
@Composable
fun AnnotationList(listing: AnnotationListing, onPick: (PageAnnotation) -> Unit) {
    val lines = listing.lines()
    var rewriting by remember { mutableStateOf<ListedAnnotation?>(null) }
    NoteRewriting(rewriting) { rewriting = null }
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(28.dp)) { Text(stringResource(R.string.annotations_empty)) }
        return
    }
    LazyColumn {
        items(lines) { line ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(line.annotation) }
                    .padding(start = 28.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(describe(line), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (line.onRewrite != null) RewriteButton { rewriting = line }
                IconButton(onClick = line.onDelete) {
                    Icon(Icons.Filled.Delete, stringResource(R.string.annotation_delete))
                }
            }
        }
    }
}

@Composable
private fun RewriteButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Filled.Edit, stringResource(R.string.note_edit)) }
}

/** The dialog in which the words of the note being rewritten are changed, if one is. */
@Composable
private fun NoteRewriting(line: ListedAnnotation?, onDone: () -> Unit) {
    val note = line?.annotation as? PageAnnotation.Note ?: return
    NoteDialog(
        onSave = { words ->
            line.onRewrite?.invoke(words)
            onDone()
        },
        onDismiss = onDone,
        initial = note.text,
    )
}

/** "Page 6 · Note: check this". */
@Composable
private fun describe(line: ListedAnnotation): String {
    val annotation = line.annotation
    val kind = when (annotation) {
        is PageAnnotation.Ink ->
            stringResource(LINE_NAMES.getValue(annotation.stroke.kind.family))
        is PageAnnotation.Highlight -> stringResource(R.string.tool_text_highlighter)
        is PageAnnotation.Note -> stringResource(R.string.annotation_note, annotation.text)
    }
    val place = stringResource(R.string.book_page, annotation.page.pageNumber)
    return "$place · $kind"
}

private val LINE_NAMES = mapOf(
    LineFamily.PEN to R.string.tool_pen,
    LineFamily.MARKER to R.string.tool_highlighter,
    LineFamily.TAPE to R.string.tool_tape,
)
