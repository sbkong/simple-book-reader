package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.LineFamily

/**
 * The box of annotation tools. A tool is taken by touching it; touching the tool in hand opens
 * what can be set for it. The tools lie in a row, or stand in a column when the box is along the
 * left or right side; either scrolls when there is not room for them all.
 */
@Composable
fun ToolBox(state: DeskState, desk: AnnotationDesk, actions: ToolbarActions) {
    var opened by remember { mutableStateOf<Opened?>(null) }
    var asked by remember { mutableStateOf<ColorAsked?>(null) }
    val shown = remember { PensShown() }
    val close = {
        opened = null
        shown.small.value = null
    }
    val setting = Setting(state, desk, actions, close, { asked = it }, shown)
    val outside = LocalTouchesOutside.current
    val box = BoxAtWork(setting, opened, outside) { opened = it }
    // A panel at its full size is shut by a touch anywhere else; the small bar stays beside the page.
    ShutFromOutside(outside, shuts = opened != null && shown.small.value == null, close)
    val upright = state.pens.more.side.upright
    Island(upright) {
        Tools(box)
        Between(upright)
        Quicks(box)
        Between(upright)
        Steps(box)
        Between(upright)
        PageSteps(actions)
    }
    asked?.let { ColorPicker(it) { asked = null } }
}

/** While something [shuts], a touch outside it calls [onShut]. */
@Composable
private fun ShutFromOutside(outside: TouchesOutside, shuts: Boolean, onShut: () -> Unit) {
    val shut by rememberUpdatedState(onShut)
    DisposableEffect(outside, shuts) {
        outside.onTouch = if (shuts) ({ shut() }) else null
        onDispose { outside.onTouch = null }
    }
}

@Composable
private fun Tools(box: BoxAtWork) {
    TOOLS.forEach { (tool, name) ->
        Box {
            val glyph = glyphOf(tool, box.pens)
            val look = Look(glyph, name, AnnotateTags.tool(tool), box.state.tool == tool, accentOf(tool, box.pens))
            BoxButton(look) { box.touch(tool) }
            if (box.opened == Opened.Panel(tool)) ToolPanel(tool, box)
        }
    }
}

/** The panel of [tool], beside the tool box on the side that faces the page. */
@Composable
private fun ToolPanel(tool: Tool, box: BoxAtWork) {
    val family = SMALL_FOR[tool].takeIf { box.setting.small.value != null }
    ToolPopup(box.pens.more.side, box.setting.onClose, narrow = family != null) {
        if (family != null) {
            SmallPanel(family, box.setting)
        } else {
            PANELS[tool].orEmpty().forEach { row -> row(box.setting) }
        }
    }
}

/** The tools whose panel can be made small, and whether it is then of the pens or of the highlighters. */
private val SMALL_FOR = mapOf(Tool.PEN to LineFamily.PEN, Tool.HIGHLIGHTER to LineFamily.MARKER)

/** The quick colours and the quick size. */
@Composable
private fun Quicks(box: BoxAtWork) {
    box.pens.more.quick.forEachIndexed { index, color -> QuickColor(color, index, box) }
    Box {
        val sized = box.pens.nibOf(box.pens.penType).size == box.pens.more.quickSize
        BoxButton(Look(Glyph.SIZE, R.string.quick_size, AnnotateTags.QUICK_SIZE, sized), box::touchQuickSize)
        if (box.opened == Opened.QuickSize) QuickSizePanel(box)
    }
}

@Composable
private fun QuickSizePanel(box: BoxAtWork) {
    ToolPopup(box.pens.more.side, box.setting.onClose) {
        SizeSlider(box.pens.more.quickSize, Sliding(R.string.quick_size, AnnotateTags.SIZE)) { size ->
            box.setting.desk.set(quickSized(box.pens, size))
        }
    }
}

@Composable
private fun QuickColor(color: InkColor, index: Int, box: BoxAtWork) {
    val name = stringResource(R.string.quick_color)
    // The colour in the pen is ringed plainly; the others faintly, so that one like the plate still shows.
    val ink = LocalContentColor.current
    val ring = if (penHas(box.state, color)) ink else ink.copy(alpha = FAINT_RING)
    Box(
        modifier = Modifier
            .size(BUTTON.dp)
            .clip(CircleShape)
            .clickable { box.touchQuick(index) }
            .testTag(AnnotateTags.quick(index))
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        val dot = Modifier.size(QUICK_DOT.dp).border(2.dp, ring, CircleShape).padding(3.dp).clip(CircleShape)
        Box(dot.background(Color(color.argb).copy(alpha = 1f)))
    }
}

/** Undo and redo, and neat shapes. */
@Composable
private fun Steps(box: BoxAtWork) {
    val drafts = box.state.drafts
    val desk = box.setting.desk
    BoxButton(Look(Glyph.UNDO, R.string.annotate_undo, AnnotateTags.UNDO, enabled = drafts.canUndo), desk::undo)
    BoxButton(Look(Glyph.REDO, R.string.annotate_redo, AnnotateTags.REDO, enabled = drafts.canRedo), desk::redo)
    BoxButton(Look(Glyph.SHAPES, R.string.tool_shapes, AnnotateTags.SHAPES, box.pens.more.shapes)) {
        box.setting.set(box.pens.more.copy(shapes = !box.pens.more.shapes))
    }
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

private const val QUICK_DOT = 30
private const val FAINT_RING = 0.18f
