package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.Pens

/** The row of annotation tools shown above the page while annotating. */
@Composable
fun AnnotationToolbar(state: DeskState, desk: AnnotationDesk, actions: ToolbarActions) {
    Surface(tonalElevation = 2.dp) {
        Column {
            ToolRow(state, desk, actions)
            PenOptionsRow(penOptions(state.tool, state.pens), desk::set)
            PenOnlyChoice(state.tool.drawsLines, state.pens, desk::set)
            EraserChoice(state.tool == Tool.ERASER, state.pens, desk::set)
        }
    }
}

/**
 * The choice that only a pen draws lines, offered while the pen or the highlighter is in hand. It
 * is for writing with the hand resting on the screen: no touch of the hand leaves a mark.
 */
@Composable
private fun PenOnlyChoice(offered: Boolean, pens: Pens, onChoose: (Pens) -> Unit) {
    if (!offered) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(pens.penOnly, role = Role.Checkbox) { onChoose(pens.copy(penOnly = it)) }
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag(AnnotateTags.PEN_ONLY),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = pens.penOnly, onCheckedChange = null)
        Text(stringResource(R.string.annotate_pen_only), Modifier.padding(start = 12.dp))
    }
}

/**
 * How the eraser works, offered while it is in hand: it takes the whole line it touches, or only
 * the part it passes over. The choice is kept, like the pens.
 */
@Composable
private fun EraserChoice(offered: Boolean, pens: Pens, onChoose: (Pens) -> Unit) {
    if (!offered) return
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ERASERS.forEach { (cuts, label, tag) ->
            FilterChip(
                selected = pens.eraserCuts == cuts,
                onClick = { onChoose(pens.copy(eraserCuts = cuts)) },
                label = { Text(stringResource(label)) },
                modifier = Modifier.testTag(tag),
            )
        }
    }
}

private val ERASERS = listOf(
    Triple(false, R.string.eraser_whole, AnnotateTags.ERASER_WHOLE),
    Triple(true, R.string.eraser_part, AnnotateTags.ERASER_PART),
)

@Composable
private fun ToolRow(state: DeskState, desk: AnnotationDesk, actions: ToolbarActions) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolChips(state.tool, desk::pick)
        UndoRedo(state.drafts.canUndo, state.drafts.canRedo, desk)
        PageSteps(actions)
    }
}

@Composable
private fun ToolChips(inHand: Tool, pick: (Tool) -> Unit) {
    TOOLS.forEach { (tool, label) ->
        FilterChip(
            selected = inHand == tool,
            onClick = { pick(afterChoosing(tool, inHand)) },
            label = { Text(stringResource(label)) },
            modifier = Modifier.testTag(AnnotateTags.tool(tool)),
        )
    }
}

/** Choosing the tool in hand puts it down. */
internal fun afterChoosing(tool: Tool, inHand: Tool): Tool = if (inHand == tool) Tool.NONE else tool

@Composable
private fun UndoRedo(canUndo: Boolean, canRedo: Boolean, desk: AnnotationDesk) {
    TextButton(desk::undo, Modifier.testTag(AnnotateTags.UNDO), enabled = canUndo) {
        Text(stringResource(R.string.annotate_undo))
    }
    TextButton(desk::redo, Modifier.testTag(AnnotateTags.REDO), enabled = canRedo) {
        Text(stringResource(R.string.annotate_redo))
    }
}

@Composable
private fun PageSteps(actions: ToolbarActions) {
    IconButton(actions.onPrevious) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.annotate_previous_page))
    }
    IconButton(actions.onNext) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.annotate_next_page))
    }
    TextButton(actions.onDone, Modifier.testTag(AnnotateTags.DONE)) {
        Text(stringResource(R.string.annotate_done))
    }
}

/**
 * Says that the annotations could not be written into the book, wherever in the book the reader is,
 * and offers to try again. Nothing is lost meanwhile: what was drawn waits and is kept.
 */
@Composable
fun SaveFailedNotice(failed: Boolean, onRetry: () -> Unit) {
    if (!failed) return
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.testTag(AnnotateTags.SAVE_FAILED)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.annotate_save_failed),
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onRetry, Modifier.testTag(AnnotateTags.SAVE_RETRY)) {
                Text(stringResource(R.string.annotate_save_retry))
            }
        }
    }
}

/**
 * Asks for the text of a note, starting from [initial] when a note is being changed. Saving an
 * empty note is the same as cancelling.
 */
@Composable
fun NoteDialog(onSave: (String) -> Unit, onDismiss: () -> Unit, initial: String = "") {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tool_note)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.testTag(AnnotateTags.NOTE_FIELD),
                placeholder = { Text(stringResource(R.string.note_hint)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isBlank()) onDismiss() else onSave(text.trim()) }) {
                Text(stringResource(R.string.note_save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.note_cancel)) } },
    )
}

private val TOOLS = listOf(
    Tool.PEN to R.string.tool_pen,
    Tool.HIGHLIGHTER to R.string.tool_highlighter,
    Tool.TEXT_HIGHLIGHTER to R.string.tool_text_highlighter,
    Tool.ERASER to R.string.tool_eraser,
    Tool.NOTE to R.string.tool_note,
)
