package com.irochi.simplebookreader.app.sample

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import com.irochi.simplebookreader.app.common.ContentsList
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.domain.reading.TocEntry
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.BoxButton
import com.irochi.simplebookreader.app.annotate.Choice
import com.irochi.simplebookreader.app.annotate.Deed
import com.irochi.simplebookreader.app.annotate.Glyph
import com.irochi.simplebookreader.app.annotate.Look
import com.irochi.simplebookreader.app.annotate.PanelTitle
import com.irochi.simplebookreader.app.annotate.SizeSlider
import com.irochi.simplebookreader.app.annotate.Sliding
import com.irochi.simplebookreader.app.annotate.Way
import com.irochi.simplebookreader.app.annotate.Ways
import com.irochi.simplebookreader.app.annotate.panelLook
import com.irochi.simplebookreader.app.common.Tokens

/**
 * The window of a tool, the eraser's, made of the parts every tool's window is made of: they
 * draw themselves as they are, or as proposed, by the look the sample is shown in.
 */
@Composable
internal fun ToolWindow(tried: Tried) {
    Column {
        Named(R.string.sample_window)
        Surface(
            Modifier.width(WINDOW_WIDE.dp),
            shape = RoundedCornerShape(Tokens.WINDOW_ROUND.dp),
            color = panelLook().panel,
            shadowElevation = 6.dp,
        ) {
            Column(Modifier.padding(bottom = 12.dp)) {
                PanelTitle(R.string.eraser_title, onClose = {})
                Ways(waysOf(tried))
                Choice(R.string.erases_highlighter, "sample-only", tried.highlighterOnly) { tried.highlighterOnly = it }
                SizeSlider(tried.size, Sliding(R.string.slider_size, "sample-size")) { tried.size = it }
                Deed(R.string.erase_page, "sample-all") {}
            }
        }
    }
}

/** The two ways of the eraser. */
private fun waysOf(tried: Tried) = listOf(
    Way(R.string.eraser_whole, "sample-whole", tried.wholeStrokes) { tried.wholeStrokes = true },
    Way(R.string.eraser_part, "sample-part", !tried.wholeStrokes) { tried.wholeStrokes = false },
)

/** The tool box with a tool in hand, its buttons the tool box's own. */
@Composable
internal fun ToolPlate(tried: Tried) {
    Column {
        Named(R.string.places_tool_box)
        Surface(
            shape = RoundedCornerShape(Tokens.PLATE_ROUND.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 3.dp,
        ) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TOOLS.forEachIndexed { at, (glyph, name) ->
                    BoxButton(Look(glyph, name, "sample-tool-$at", at == tried.tool)) { tried.tool = at }
                }
            }
        }
    }
}

/** A list of a book's panel: its chapters, the one being read plain to see, drawn by the panel's own list. */
@Composable
internal fun PanelList(tried: Tried) {
    Column(Modifier.width(LIST_WIDE.dp)) {
        Named(R.string.places_list)
        val edge = MaterialTheme.colorScheme.outlineVariant
        val framed = Modifier.border(1.dp, edge, MaterialTheme.shapes.small).height(LIST_TALL.dp)
        Surface(framed, MaterialTheme.shapes.small) {
            ContentsList(CHAPTERS, beingRead = tried.chapter) { tried.chapter = it }
        }
    }
}

/** A menu's choices, as the library's menu of arranging has them: one ticked, or as proposed filled in. */
@Composable
internal fun MenuRows(tried: Tried) {
    Column(Modifier.width(LIST_WIDE.dp)) {
        Named(R.string.sample_menu)
        val ground = MaterialTheme.colorScheme.surfaceContainer
        Surface(shape = MaterialTheme.shapes.extraSmall, color = ground, shadowElevation = 3.dp) {
            Column(Modifier.padding(vertical = 8.dp)) {
                ORDERS.forEachIndexed { at, name -> MenuChoice(name, checked = at == tried.order) { tried.order = at } }
            }
        }
    }
}

/** A book's chapters, two of them within the first. */
private val CHAPTERS = listOf(
    TocEntry("1", depth = 0, target = 0),
    TocEntry("1.1", depth = 1, target = 1),
    TocEntry("1.2", depth = 1, target = 2),
    TocEntry("2", depth = 0, target = 3),
)

private val ORDERS = listOf(R.string.theme_light, R.string.theme_dark, R.string.theme_sepia)
private val TOOLS = listOf(
    Glyph.PEN to R.string.tool_pen,
    Glyph.HIGHLIGHTER to R.string.tool_highlighter,
    Glyph.ERASER to R.string.tool_eraser,
    Glyph.SELECT to R.string.tool_select,
)
private const val WINDOW_WIDE = 300
private const val LIST_WIDE = 280
private const val LIST_TALL = 220
