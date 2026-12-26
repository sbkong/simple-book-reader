package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.app.common.appearing
import com.irochi.simplebookreader.app.annotate.ExportRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.library.PageCount

/** What the menu offers to do with the book itself: change its pages, or hand out a copy with the annotations in it. */
class BookDeeds(val onEditPages: () -> Unit, val onExport: () -> Unit)

/**
 * What can be done with the book itself: its pages changed, or a copy of it handed out, which is
 * [asked] for when the reader wants one. Nothing for a book that is no file of the reader's.
 */
internal fun CoroutineScope.deedsWith(
    onExport: ((ExportRequest) -> Unit)?,
    onEditPages: () -> Unit,
    asked: suspend () -> ExportRequest,
): BookDeeds? = onExport?.let { export -> BookDeeds(onEditPages) { launch { export(asked()) } } }

/** Where changing the book's pages stands: not asked for, being chosen, being done, or just failed. */
internal enum class PageEditStep { AWAY, CHOOSING, WORKING, FAILED }

/** The pages on screen that can be changed, how many the book has, and what the reader decides. */
internal class PageEditAsk(
    val pages: List<PageIndex>,
    val count: PageCount,
    val step: PageEditStep,
    val onEdit: (PageEdit) -> Unit,
    val onDismiss: () -> Unit,
    /** Takes the last change back; null when there is none that can be. */
    val onTakeBack: (() -> Unit)? = null,
)

/**
 * Asks what to do to a page on screen: put a blank page before or behind it, turn it, or take it
 * out. With two pages on screen the reader first says which. Taking a page out is asked about
 * once more, since it cannot be undone.
 */
@Composable
internal fun PageEditDialog(ask: PageEditAsk) {
    if (ask.step == PageEditStep.AWAY) return
    var chosen by remember(ask.pages) { mutableStateOf(ask.pages.first()) }
    var removing by remember { mutableStateOf(false) }
    if (removing) {
        RemoveQuestion(chosen, onRemove = { ask.onEdit(PageEdit.Remove(chosen)) }) { removing = false }
        return
    }
    AlertDialog(
        onDismissRequest = ask.onDismiss,
        title = { Text(stringResource(R.string.page_edit)) },
        text = {
            Column {
                if (ask.pages.size > 1) ask.pages.forEach { page -> PageChoice(page, page == chosen) { chosen = page } }
                Deeds(chosen, ask) { removing = true }
                Standing(ask.step)
            }
        },
        confirmButton = { TextButton(ask.onDismiss) { Text(stringResource(R.string.page_edit_close)) } },
        modifier = Modifier.appearing().testTag(ReaderTags.PAGE_EDIT),
    )
}

@Composable
private fun PageChoice(page: PageIndex, chosen: Boolean, onChoose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(chosen, onClick = onChoose).testTag(ReaderTags.pageToEdit(page)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = chosen, onClick = null)
        Text(stringResource(R.string.book_page, page.pageNumber))
    }
}

/** Everything that can be done to the page. Nothing can be while a change is being made, and the only page stays. */
@Composable
private fun Deeds(page: PageIndex, ask: PageEditAsk, onRemove: () -> Unit) {
    val idle = ask.step != PageEditStep.WORKING
    EDITS.forEach { (label, edit) -> Deed(label, idle) { ask.onEdit(edit(page)) } }
    Deed(R.string.page_edit_remove, idle && ask.count.value > 1, onRemove)
    ask.onTakeBack?.let { Deed(R.string.page_edit_take_back, idle, it) }
}

@Composable
private fun Deed(label: Int, enabled: Boolean, onDo: () -> Unit) {
    TextButton(onDo, Modifier.fillMaxWidth(), enabled = enabled) { Text(stringResource(label)) }
}

/** What is going on: the change is being made, or the last one could not be. */
@Composable
private fun Standing(step: PageEditStep) {
    val working = Modifier.size(24.dp).testTag(ReaderTags.PAGE_EDIT_WORKING)
    if (step == PageEditStep.WORKING) CircularProgressIndicator(working)
    if (step == PageEditStep.FAILED) {
        Text(stringResource(R.string.page_edit_failed), color = MaterialTheme.colorScheme.error)
    }
    Text(stringResource(R.string.page_edit_about), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun RemoveQuestion(page: PageIndex, onRemove: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(R.string.page_edit_remove_title, page.pageNumber)) },
        text = { Text(stringResource(R.string.page_edit_remove_message)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onKeep()
                    onRemove()
                },
            ) { Text(stringResource(R.string.page_edit_remove_confirm)) }
        },
        dismissButton = { TextButton(onKeep) { Text(stringResource(R.string.page_edit_remove_cancel)) } },
    )
}

private val EDITS: List<Pair<Int, (PageIndex) -> PageEdit>> = listOf(
    R.string.page_edit_blank_before to { page -> PageEdit.AddBlank(page, after = false) },
    R.string.page_edit_blank_after to { page -> PageEdit.AddBlank(page, after = true) },
    R.string.page_edit_turn_left to { page -> PageEdit.Rotate(page, clockwise = false) },
    R.string.page_edit_turn_right to { page -> PageEdit.Rotate(page, clockwise = true) },
)
