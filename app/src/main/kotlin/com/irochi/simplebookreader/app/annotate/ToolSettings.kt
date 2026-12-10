package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.Erasable
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.Pens

/**
 * What can be set for [tool], shown when the tool in hand is touched again: its colours and
 * thicknesses if it has them, and under them what else there is to choose. Every choice is kept
 * for every book.
 */
@Composable
internal fun ToolSettings(tool: Tool, setting: Setting) {
    Column(Modifier.widthIn(min = PANEL.dp).padding(vertical = 4.dp)) {
        OptionsRow(penOptions(tool, setting.pens), setting.desk::set)
        PANELS[tool]?.invoke(setting)
    }
}

private val PANELS: Map<Tool, @Composable (Setting) -> Unit> = mapOf(
    Tool.PEN to { LineSettings(it) },
    Tool.HIGHLIGHTER to { LineSettings(it) },
    Tool.TAPE to { TapeSettings(it) },
    Tool.ERASER to { EraserSettings(it) },
    Tool.SELECT to { SelectSettings(it) },
)

@Composable
private fun LineSettings(setting: Setting) {
    Straight(setting)
    Choice(R.string.annotate_pen_only, AnnotateTags.PEN_ONLY, setting.pens.penOnly) {
        setting.desk.set(setting.pens.copy(penOnly = it))
    }
}

@Composable
private fun TapeSettings(setting: Setting) {
    val touchUps = setting.desk.touchUps
    Straight(setting)
    Choice(R.string.tape_lift, AnnotateTags.TAPES_LIFTED, setting.state.tapesLifted, touchUps::liftTapes)
    Deed(R.string.tape_clear, AnnotateTags.TAPES_CLEAR) { touchUps.clearTapes(setting.actions.page()) }
}

@Composable
private fun EraserSettings(setting: Setting) {
    Chips(eraserWays(setting.pens, setting.desk::set))
    Chips(erasables(setting.pens, setting.desk::set))
    Deed(R.string.erase_page, AnnotateTags.ERASE_PAGE) { setting.desk.touchUps.clearLines(setting.actions.page()) }
}

/** The eraser takes whole lines or only the part under it. */
private fun eraserWays(pens: Pens, set: (Pens) -> Unit) = listOf(
    Chip(R.string.eraser_whole, AnnotateTags.ERASER_WHOLE, !pens.eraserCuts) { set(pens.copy(eraserCuts = false)) },
    Chip(R.string.eraser_part, AnnotateTags.ERASER_PART, pens.eraserCuts) { set(pens.copy(eraserCuts = true)) },
)

/** What the eraser takes: everything, only highlighting, or only tapes. */
private fun erasables(pens: Pens, set: (Pens) -> Unit) = ERASABLES.map { (what, name) ->
    Chip(name, AnnotateTags.erases(what.name), pens.more.erases == what) {
        set(pens.copy(more = pens.more.copy(erases = what)))
    }
}

@Composable
private fun SelectSettings(setting: Setting) {
    Chips(selectWays(setting.pens.more, setting::set))
    PartlyChoice(setting)
    Deed(R.string.select_all, AnnotateTags.SELECT_ALL, setting::selectEverything)
}

/** Whether a line only partly inside the loop is picked too. */
@Composable
private fun PartlyChoice(setting: Setting) {
    Choice(R.string.select_partly, AnnotateTags.SELECT_PARTLY, setting.pens.more.partly, setting::takePartly)
}

/** The selection tool draws a free loop or drags out a rectangle. */
private fun selectWays(tools: MoreTools, set: (MoreTools) -> Unit) = listOf(
    Chip(R.string.select_free, AnnotateTags.SELECT_FREE, !tools.boxSelect) { set(tools.copy(boxSelect = false)) },
    Chip(R.string.select_box, AnnotateTags.SELECT_BOX, tools.boxSelect) { set(tools.copy(boxSelect = true)) },
)

/** Whether a line drawn nearly straight is made straight; the one choice is for every tool that draws lines. */
@Composable
private fun Straight(setting: Setting) {
    val tools = setting.pens.more
    Choice(R.string.tool_straight, AnnotateTags.STRAIGHT, tools.straight) { setting.set(tools.copy(straight = it)) }
}

private val ERASABLES = listOf(
    Erasable.ALL to R.string.erases_all,
    Erasable.HIGHLIGHTER to R.string.erases_highlighter,
    Erasable.TAPE to R.string.erases_tape,
)

private const val PANEL = 280
