package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.PenColor
import com.irochi.simplebookreader.domain.annotation.Pens

/**
 * The box of annotation tools. A tool is taken by touching it; touching the tool in hand opens
 * what can be set for it. The tools lie in a row, or stand in a column when the box is along the
 * left or right side; either scrolls when there is not room for them all.
 */
@Composable
fun ToolBox(state: DeskState, desk: AnnotationDesk, actions: ToolbarActions) {
    var settingsOf by remember { mutableStateOf<Tool?>(null) }
    Surface(Modifier.testTag(AnnotateTags.TOOL_BOX), tonalElevation = 2.dp) {
        Strip(state.pens.more.side.upright) {
            TOOLS.forEach { (tool, name) ->
                Box {
                    val inHand = state.tool == tool
                    val look = Look(tool.glyph, name, AnnotateTags.tool(tool), inHand, accentOf(tool, state.pens))
                    BoxButton(look) {
                        settingsOf = toolAfterTouch(tool, state.tool, desk::pick)
                    }
                    DropdownMenu(expanded = settingsOf == tool, onDismissRequest = { settingsOf = null }) {
                        ToolSettings(tool, Setting(state, desk, actions) { settingsOf = null })
                    }
                }
            }
            QuickColors(state.pens, desk)
            val undo = Look(Glyph.UNDO, R.string.annotate_undo, AnnotateTags.UNDO, enabled = state.drafts.canUndo)
            BoxButton(undo, desk::undo)
            val redo = Look(Glyph.REDO, R.string.annotate_redo, AnnotateTags.REDO, enabled = state.drafts.canRedo)
            BoxButton(redo, desk::redo)
            BoxButton(Look(Glyph.SHAPES, R.string.tool_shapes, AnnotateTags.SHAPES, state.pens.more.shapes)) {
                desk.set(state.pens.copy(more = state.pens.more.copy(shapes = !state.pens.more.shapes)))
            }
            PageSteps(actions)
        }
    }
}

/**
 * What touching a tool on the box does. A tool not in hand is taken with [pick]. The tool in hand
 * is not put down: what can be set for it is to be shown, and that tool is returned for it.
 */
internal fun toolAfterTouch(touched: Tool, inHand: Tool, pick: (Tool) -> Unit): Tool? =
    if (touched == inHand) {
        touched.takeIf { it in WITH_SETTINGS }
    } else {
        pick(touched)
        null
    }

/** The colour a tool is set to, shown on its button; null for a tool without one. */
internal fun accentOf(tool: Tool, pens: Pens): Color? = when (tool) {
    Tool.PEN -> Color(pens.penColor.argb)
    Tool.HIGHLIGHTER, Tool.TEXT_HIGHLIGHTER -> Color(pens.markerColor.argb or OPAQUE)
    Tool.TAPE -> Color(pens.more.tapeColor.argb)
    Tool.STYLE -> Color(pens.more.styleColor.argb)
    else -> null
}

/** The tools in a row, or in a column when the box stands [upright]. */
@Composable
private fun Strip(upright: Boolean, tools: @Composable () -> Unit) {
    if (upright) {
        Column(
            Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { tools() }
    } else {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { tools() }
    }
}

/** How a button on the box looks and what tests and screen readers know it by. */
internal class Look(
    val glyph: Glyph,
    val name: Int,
    val tag: String,
    val chosen: Boolean = false,
    val accent: Color? = null,
    val enabled: Boolean = true,
)

@Composable
internal fun BoxButton(look: Look, onClick: () -> Unit) {
    val name = stringResource(look.name)
    val back = if (look.chosen) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Box(
        modifier = Modifier
            .size(BUTTON.dp)
            .clip(CircleShape)
            .background(back)
            .clickable(enabled = look.enabled, role = Role.Button, onClick = onClick)
            .alpha(if (look.enabled) 1f else FADED)
            .testTag(look.tag)
            .semantics {
                contentDescription = name
                selected = look.chosen
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            ToolGlyph(look.glyph, look.accent)
        }
    }
}

/** The pen colours used last. Touching one takes the pen in that colour. */
@Composable
private fun QuickColors(pens: Pens, desk: AnnotationDesk) {
    pens.more.quick.forEach { color ->
        val name = stringResource(R.string.quick_color)
        Box(
            modifier = Modifier
                .size(BUTTON.dp)
                .clip(CircleShape)
                .clickable { takePenIn(color, pens, desk) }
                .testTag(AnnotateTags.quick(color.name))
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            val ring = if (pens.penColor == color) MaterialTheme.colorScheme.primary else Color.Transparent
            val dot = Modifier.size(QUICK_DOT.dp).border(2.dp, ring, CircleShape).padding(3.dp).clip(CircleShape)
            Box(dot.background(Color(color.argb)))
        }
    }
}

/** A quick colour sets the pen to it and puts the pen in hand, whatever was in hand before. */
internal fun takePenIn(color: PenColor, pens: Pens, desk: AnnotationDesk) {
    desk.set(pens.copy(penColor = color))
    desk.pick(Tool.PEN)
}

@Composable
private fun PageSteps(actions: ToolbarActions) {
    PlainButton(R.string.annotate_previous_page, null, actions.onPrevious) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null)
    }
    PlainButton(R.string.annotate_next_page, null, actions.onNext) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
    PlainButton(R.string.annotate_done, AnnotateTags.DONE, actions.onDone) { Icon(Icons.Filled.Check, null) }
}

@Composable
private fun PlainButton(name: Int, tag: String?, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val says = stringResource(name)
    Box(
        modifier = Modifier
            .size(BUTTON.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (tag == null) Modifier else Modifier.testTag(tag))
            .semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { picture() }
}

private val TOOLS = listOf(
    Tool.PEN to R.string.tool_pen,
    Tool.HIGHLIGHTER to R.string.tool_highlighter,
    Tool.TEXT_HIGHLIGHTER to R.string.tool_text_highlighter,
    Tool.ERASER to R.string.tool_eraser,
    Tool.SELECT to R.string.tool_select,
    Tool.TAPE to R.string.tool_tape,
    Tool.STYLE to R.string.tool_style,
    Tool.NOTE to R.string.tool_note,
)

/** The tools that have something to set. */
private val WITH_SETTINGS = setOf(Tool.PEN, Tool.HIGHLIGHTER, Tool.ERASER, Tool.SELECT, Tool.TAPE, Tool.STYLE)

private const val OPAQUE = 0xFF000000.toInt()
private const val BUTTON = 44
private const val QUICK_DOT = 30
private const val FADED = 0.38f
