package com.irochi.simplebookreader.app.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.irochi.simplebookreader.app.annotate.ToolGlyph
import com.irochi.simplebookreader.app.annotate.Way
import com.irochi.simplebookreader.app.annotate.Ways
import com.irochi.simplebookreader.app.annotate.panelLook
import com.irochi.simplebookreader.app.common.ChoiceRow
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.SwitchRow
import com.irochi.simplebookreader.app.common.Tokens

/** The window of a tool, the eraser's: as it is, or as [proposed], made of the same rows as the settings. */
@Composable
internal fun ToolWindow(proposed: Boolean, tried: Tried) {
    Column {
        Named(R.string.sample_window)
        val ground = if (proposed) MaterialTheme.colorScheme.surfaceContainerHigh else panelLook().panel
        Surface(
            Modifier.width(WINDOW_WIDE.dp),
            shape = RoundedCornerShape(Tokens.WINDOW_ROUND.dp),
            color = ground,
            shadowElevation = 6.dp,
        ) { Column(Modifier.padding(bottom = 12.dp)) { if (proposed) WindowProposed(tried) else WindowAsItIs(tried) } }
    }
}

/** The window's own colours, round buttons, switch and letters. */
@Composable
private fun WindowAsItIs(tried: Tried) {
    PanelTitle(R.string.eraser_title, onClose = {})
    Ways(waysOf(tried))
    Choice(R.string.erases_highlighter, "sample-only", tried.highlighterOnly) { tried.highlighterOnly = it }
    Sized(tried)
    Deed(R.string.erase_page, "sample-all") {}
}

/** The two ways of the eraser, as the window has them now. */
private fun waysOf(tried: Tried) = listOf(
    Way(R.string.eraser_whole, "sample-whole", tried.wholeStrokes) { tried.wholeStrokes = true },
    Way(R.string.eraser_part, "sample-part", !tried.wholeStrokes) { tried.wholeStrokes = false },
)

/** How large the eraser is: the slider both looks have, in the colours of whichever is shown. */
@Composable
private fun Sized(tried: Tried) {
    SizeSlider(tried.size, Sliding(R.string.slider_size, "sample-size")) { tried.size = it }
}

/** The rows, the switch, the letters and the way out that the settings have, in the theme's colours. */
@Composable
private fun WindowProposed(tried: Tried) {
    WindowHead()
    WaysProposed(tried)
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    SwitchRow(stringResource(R.string.erases_highlighter), tried.highlighterOnly) { tried.highlighterOnly = it }
    Sized(tried)
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    TextButton({}, Modifier.fillMaxWidth()) { Text(stringResource(R.string.erase_page)) }
}

/** What the window is for, and the way out that every window is to have. */
@Composable
private fun WindowHead() {
    val head = Modifier.padding(start = Tokens.EDGE.dp, end = 4.dp, top = 8.dp)
    Row(head, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.eraser_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        IconButton({}) { Icon(LineIcons.Close, stringResource(R.string.settings_close)) }
    }
}

/** The two ways of the eraser, as rows to choose among. */
@Composable
private fun WaysProposed(tried: Tried) {
    ChoiceRow(stringResource(R.string.eraser_whole), tried.wholeStrokes) { tried.wholeStrokes = true }
    ChoiceRow(stringResource(R.string.eraser_part), !tried.wholeStrokes) { tried.wholeStrokes = false }
}

/** The tool box with a tool in hand: as it is, or as [proposed], the tool in hand on the ground a chosen row has. */
@Composable
internal fun ToolPlate(proposed: Boolean, tried: Tried) {
    Column {
        Named(R.string.places_tool_box)
        Surface(
            shape = RoundedCornerShape(Tokens.PLATE_ROUND.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 3.dp,
        ) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TOOLS.forEachIndexed { at, (glyph, name) ->
                    val inHand = at == tried.tool
                    if (proposed) {
                        PlateTool(glyph, inHand) { tried.tool = at }
                    } else {
                        BoxButton(Look(glyph, name, "sample-tool-$at", inHand)) { tried.tool = at }
                    }
                }
            }
        }
    }
}

/** A tool on the plate as proposed: in hand, it lies on the filled ground a chosen row lies on. */
@Composable
private fun PlateTool(glyph: Glyph, inHand: Boolean, onTake: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(TOOL.dp)
            .clip(CircleShape)
            .background(if (inHand) colours.secondaryContainer else Color.Transparent)
            .clickable(role = Role.Button, onClick = onTake),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (inHand) colours.onSecondaryContainer else colours.onSurfaceVariant
        ToolGlyph(glyph, modifier = Modifier.size(GLYPH.dp), tint = ink)
    }
}

private val TOOLS = listOf(
    Glyph.PEN to R.string.tool_pen,
    Glyph.HIGHLIGHTER to R.string.tool_highlighter,
    Glyph.ERASER to R.string.tool_eraser,
    Glyph.SELECT to R.string.tool_select,
)
private const val WINDOW_WIDE = 300
private const val TOOL = 40
private const val GLYPH = 26
