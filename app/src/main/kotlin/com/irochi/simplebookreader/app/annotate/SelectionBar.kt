package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.lineWidth
import com.irochi.simplebookreader.domain.annotation.recoloured

/**
 * Shown over the pages while lines are picked out: they can be cut, copied or removed, and given
 * another colour or thickness. With the selection tool in hand and something copied, it offers to
 * put that down on the page on screen.
 */
@Composable
fun SelectionBar(state: DeskState, desk: AnnotationDesk, actions: ToolbarActions, modifier: Modifier = Modifier) {
    val picked = state.selection
    val canPaste = state.tool == Tool.SELECT && state.clipboard.isNotEmpty()
    if (picked == null && !canPaste) return
    Surface(modifier.testTag(AnnotateTags.SELECTION_BAR), tonalElevation = 4.dp, shadowElevation = 4.dp) {
        Column {
            Row(Modifier.padding(horizontal = 4.dp)) {
                if (picked != null) {
                    Deed(R.string.selection_cut, AnnotateTags.CUT, desk.selecting::cut)
                    Deed(R.string.selection_copy, AnnotateTags.COPY, desk.selecting::copy)
                    Deed(R.string.selection_delete, AnnotateTags.DELETE, desk.selecting::delete)
                }
                if (canPaste) {
                    Deed(R.string.selection_paste, AnnotateTags.PASTE) { desk.selecting.paste(actions.page(), MIDDLE) }
                }
            }
            if (picked != null) OptionsRow(selectionOptions()) { change -> desk.selecting.change(change) }
        }
    }
}

/**
 * What the lines picked can be given: each colour and each thickness, with what it makes of a
 * line. None is shown as chosen, since the lines picked may differ among themselves.
 */
internal fun selectionOptions(): List<Option<(PageAnnotation) -> PageAnnotation>> = solidOptions(
    Chosen(null, null),
    { color -> { line: PageAnnotation -> line.recoloured(InkColor(color.argb)) } },
    { width -> { line: PageAnnotation -> line.lineWidth(width) } },
)

private const val HALFWAY = 0.5f
private val MIDDLE = PagePoint(HALFWAY, HALFWAY)
