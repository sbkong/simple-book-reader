package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import com.irochi.simplebookreader.app.common.LocalProposedLook
import com.irochi.simplebookreader.app.common.Tokens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.lineSize
import com.irochi.simplebookreader.domain.annotation.recoloured

/**
 * Shown over the pages while lines are picked out: they can be cut, copied or removed, or given
 * another size and colour under "change style". With the selection tool in hand and something
 * copied, it offers to put that down on the page on screen, for as long as the reader likes.
 * Where that offer is all the bar holds, a cross beside it lets go of what was copied and the bar
 * goes away; while something is picked the bar goes with the selection, and needs no cross.
 */
@Composable
fun SelectionBar(state: DeskState, desk: AnnotationDesk, actions: ToolbarActions, modifier: Modifier = Modifier) {
    val canPaste = state.tool == Tool.SELECT && state.clipboard.isNotEmpty()
    if (state.selection == null && !canPaste) return
    var styling by remember(state.selection == null) { mutableStateOf(false) }
    var asked by remember { mutableStateOf<ColorAsked?>(null) }
    val bar = BarAtWork(state, desk, actions) { asked = it }
    // As proposed it is rounded as every plate that floats over a page is.
    val round = if (LocalProposedLook.current) RoundedCornerShape(Tokens.PLATE_ROUND.dp) else RectangleShape
    Surface(modifier.testTag(AnnotateTags.SELECTION_BAR), round, tonalElevation = 4.dp, shadowElevation = 4.dp) {
        Column {
            BarDeeds(bar, canPaste) { styling = !styling }
            if (styling && state.selection != null) SelectionStyle(bar)
        }
    }
    asked?.let { ColorPicker(it) { asked = null } }
}

/** What the bar works with. [ask] opens the picker for any colour. */
internal class BarAtWork(
    val state: DeskState,
    val desk: AnnotationDesk,
    val actions: ToolbarActions,
    val ask: (ColorAsked) -> Unit,
) {
    fun recolor(color: InkColor) = desk.selecting.change { it.recoloured(color) }

    fun resize(size: Int) = desk.selecting.change { it.lineSize(size) }

    fun paste() = desk.selecting.paste(actions.page(), MIDDLE, actions.pages())

    /** The colours to give what is picked; none is shown as chosen, since the lines picked may differ. */
    fun palette() = Palette(Palettes.INK, state.pens.more.recent, chosen = null) {
        ask(ColorAsked(state.pens.more.style.color, state.pens.more.recent, ::recolor))
    }
}

@Composable
private fun BarDeeds(bar: BarAtWork, canPaste: Boolean, onStyle: () -> Unit) {
    Row(Modifier.padding(horizontal = 4.dp)) {
        if (bar.state.selection != null) PickedDeeds(bar, onStyle)
        if (canPaste) BarButton(R.string.selection_paste, AnnotateTags.PASTE, bar::paste)
        if (canPaste && bar.state.selection == null) PasteAway(bar)
    }
}

@Composable
private fun PasteAway(bar: BarAtWork) {
    IconButton({ bar.desk.selecting.forget() }, Modifier.testTag(AnnotateTags.PASTE_AWAY)) {
        Icon(LineIcons.Close, stringResource(R.string.selection_paste_away))
    }
}

@Composable
private fun PickedDeeds(bar: BarAtWork, onStyle: () -> Unit) {
    BarButton(R.string.selection_cut, AnnotateTags.CUT, bar.desk.selecting::cut)
    BarButton(R.string.selection_copy, AnnotateTags.COPY, bar.desk.selecting::copy)
    BarButton(R.string.selection_delete, AnnotateTags.DELETE, bar.desk.selecting::delete)
    BarButton(R.string.tool_style, AnnotateTags.STYLE_SELECTION, onStyle)
}

/** A size and a colour for everything picked. The slider starts at the style tool's size. */
@Composable
private fun SelectionStyle(bar: BarAtWork) {
    var size by remember { mutableStateOf(bar.state.pens.more.style.size) }
    Column(Modifier.width(STYLE_WIDTH.dp)) {
        SizeSlider(size, Sliding(R.string.slider_size, AnnotateTags.SIZE)) {
            size = it
            bar.resize(it)
        }
        PalettePages(bar.palette(), bar::recolor)
    }
}

@Composable
private fun BarButton(name: Int, tag: String, onDo: () -> Unit) {
    TextButton(onDo, Modifier.testTag(tag)) { Text(stringResource(name)) }
}

private const val HALFWAY = 0.5f
private val MIDDLE = PagePoint(HALFWAY, HALFWAY)
private const val STYLE_WIDTH = 330
