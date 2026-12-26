package com.irochi.simplebookreader.app.epub

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.FloatMenu
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.HighlightColor

/**
 * Every highlight in the book and everything [drawn] in it by hand, from front to back. Choosing a
 * highlight calls [onPick]; each can be deleted.
 */
@Composable
fun HighlightList(
    highlights: List<EpubHighlight>,
    onPick: (EpubHighlight) -> Unit,
    onRemove: (EpubHighlight) -> Unit,
    drawn: DrawnListed = DrawnListed.NONE,
) {
    val lines = remember(highlights, drawn.strokes) { listedInBook(highlights, drawn.strokes) }
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(28.dp)) { Text(stringResource(R.string.annotations_empty)) }
        return
    }
    LazyColumn {
        items(lines, key = { it.key }) { line ->
            when (line) {
                is ListedInBook.Marked -> {
                    val highlight = line.highlight
                    HighlightRow(highlight, { onPick(highlight) }) { onRemove(highlight) }
                }
                is ListedInBook.Drawn -> DrawnRow(line.stroke, drawn)
            }
        }
    }
}

@Composable
private fun HighlightRow(highlight: EpubHighlight, onPick: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onPick).padding(start = 28.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(DOT.dp).clip(CircleShape).background(Color(highlight.color.argb)))
        HighlightLine(highlight, Modifier.weight(1f).padding(start = 12.dp))
        IconButton(onClick = onRemove) { Icon(LineIcons.Delete, stringResource(R.string.annotation_delete)) }
    }
}

/** "37% · the marked words", with the note under it when there is one. */
@Composable
private fun HighlightLine(highlight: EpubHighlight, modifier: Modifier) {
    Column(modifier) {
        val place = stringResource(R.string.epub_progress, highlight.location.percent)
        Text("$place · ${highlight.text}", maxLines = 2, overflow = TextOverflow.Ellipsis)
        highlight.note?.let { Text(stringResource(R.string.annotation_note, it), maxLines = 2) }
    }
}

/** What the reader can do to the highlight they have open. */
class HighlightActions(
    val onPaint: (HighlightColor) -> Unit,
    val onWrite: (String) -> Unit,
    val onRemove: () -> Unit,
    val onDone: () -> Unit,
)

/** Shows one highlight so its colour and note can be changed, or the highlight removed. */
@Composable
fun HighlightDialog(highlight: EpubHighlight, actions: HighlightActions) {
    var note by remember(highlight.id) { mutableStateOf(highlight.note.orEmpty()) }
    val finish = {
        actions.onWrite(note)
        actions.onDone()
    }
    val delete = {
        actions.onRemove()
        actions.onDone()
    }
    AlertDialog(
        onDismissRequest = finish,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(R.string.highlight_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(highlight.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    COLORS.keys.forEach { ColorChoice(it, it == highlight.color, actions.onPaint) }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.testTag(EpubTags.HIGHLIGHT_NOTE),
                    placeholder = { Text(stringResource(R.string.note_hint)) },
                )
            }
        },
        confirmButton = { TextButton(finish) { Text(stringResource(R.string.highlight_done)) } },
        dismissButton = { TextButton(delete) { Text(stringResource(R.string.highlight_delete)) } },
    )
}

@Composable
private fun ColorChoice(color: HighlightColor, chosen: Boolean, onPaint: (HighlightColor) -> Unit) {
    val name = stringResource(COLORS.getValue(color))
    val ring = if (chosen) MaterialTheme.colorScheme.onSurface else Color.Transparent
    Box(
        Modifier
            .size(CHOICE.dp)
            .border(2.dp, ring, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(Color(color.argb))
            .clickable { onPaint(color) }
            .semantics {
                contentDescription = name
                selected = chosen
            },
    )
}

/** The top-bar button and menu for taking the book's notes out of the app, or bringing some in. */
@Composable
fun NotesMenu(onExport: (NotesExport) -> Unit, onImport: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val pick: (() -> Unit) -> Unit = { action ->
        open = false
        action()
    }
    // The menu is put beside its own button, and unfolds from it.
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag(EpubTags.NOTES_MENU)) {
            Icon(LineIcons.Export, stringResource(R.string.notes_menu))
        }
        FloatMenu(expanded = open, onDismissRequest = { open = false }) {
            EXPORTS.forEach { (kind, label) -> MenuChoice(label) { pick { onExport(kind) } } }
            HorizontalDivider()
            MenuChoice(R.string.notes_import) { pick(onImport) }
        }
    }
}

/** The six shared colours as they are shown in lists and choices. */
internal val HighlightColor.argb: Long
    get() = when (this) {
        HighlightColor.PINK -> PINK
        HighlightColor.ORANGE -> ORANGE
        HighlightColor.YELLOW -> YELLOW
        HighlightColor.GREEN -> GREEN
        HighlightColor.BLUE -> BLUE
        HighlightColor.PURPLE -> PURPLE
    }

private val COLORS = mapOf(
    HighlightColor.YELLOW to R.string.color_yellow,
    HighlightColor.GREEN to R.string.color_green,
    HighlightColor.BLUE to R.string.color_blue,
    HighlightColor.PINK to R.string.color_pink,
    HighlightColor.ORANGE to R.string.color_orange,
    HighlightColor.PURPLE to R.string.color_purple,
)

private val EXPORTS = listOf(
    NotesExport.ANNOTATION_FILE to R.string.notes_export_file,
    NotesExport.EPUB_WITH_NOTES to R.string.notes_export_epub,
    NotesExport.WEB_PAGE to R.string.notes_export_html,
    NotesExport.MARKDOWN to R.string.notes_export_markdown,
)

private const val PINK = 0xFFF48FB1
private const val ORANGE = 0xFFFFB74D
private const val YELLOW = 0xFFFFEB3B
private const val GREEN = 0xFFAED581
private const val BLUE = 0xFF64B5F6
private const val PURPLE = 0xFFBA68C8
internal const val DOT = 14
private const val CHOICE = 36
