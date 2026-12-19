package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.Between
import com.irochi.simplebookreader.app.annotate.BoxButton
import com.irochi.simplebookreader.app.annotate.Glyph
import com.irochi.simplebookreader.app.annotate.Island
import com.irochi.simplebookreader.app.annotate.Look
import com.irochi.simplebookreader.app.annotate.PlainButton
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.accentOf
import com.irochi.simplebookreader.app.annotate.glyphOf
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.LocalFloatTop
import com.irochi.simplebookreader.domain.reading.Side

/**
 * The tools for drawing on an EPUB's pages: the same plate, pictures and buttons as the tool box
 * of a book with pages, with the tools an EPUB has: pen, highlighter and eraser, taking back the
 * last line, turning the page, and being done. The pen and the highlighter are the ones set for
 * books with pages, and show the colour they are set to.
 */
@Composable
internal fun BoxScope.InkBar(state: InkState, ink: EpubInkViewModel, hand: InkHand) {
    // In a row with the book's own buttons, which begin under the row of open books where that floats over the book.
    val place = Modifier.align(Alignment.TopCenter).padding(top = LocalFloatTop.current)
    Box(place.testTag(EpubTags.INK_BAR)) {
        Island(upright = false) {
            TOOLS.forEach { tool ->
                val glyph = glyphOf(tool.like, state.pens)
                val chosen = state.tool == tool.tool
                val look = Look(glyph, tool.name, EpubTags.inkTool(tool.tool), chosen, accentOf(tool.like, state.pens))
                BoxButton(look) { ink.pick(tool.tool) }
            }
            Between(upright = false)
            val undo = Look(Glyph.UNDO, R.string.epub_ink_undo, EpubTags.INK_UNDO, enabled = state.undoable > 0)
            BoxButton(undo, ink::undo)
            Between(upright = false)
            PlainButton(R.string.epub_ink_turn_left, null, { hand.onTurn(Side.LEFT) }) { Icon(LineIcons.Before, null) }
            PlainButton(R.string.epub_ink_turn_right, null, { hand.onTurn(Side.RIGHT) }) { Icon(LineIcons.Next, null) }
            PlainButton(R.string.annotate_done, EpubTags.INK_DONE, ink::finish) { Icon(LineIcons.Check, null) }
        }
    }
}

/** A tool of an EPUB, its name, and the tool of a book with pages it looks [like]. */
private class BarTool(val tool: InkTool, val name: Int, val like: Tool)

private val TOOLS = listOf(
    BarTool(InkTool.PEN, R.string.tool_pen, Tool.PEN),
    BarTool(InkTool.MARKER, R.string.tool_highlighter, Tool.HIGHLIGHTER),
    BarTool(InkTool.ERASER, R.string.tool_eraser, Tool.ERASER),
)
