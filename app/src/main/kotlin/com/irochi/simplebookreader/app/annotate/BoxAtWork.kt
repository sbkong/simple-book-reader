package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.hex

/** What is open beside the tool box: the panel of one tool, or the slider of the quick size. */
internal sealed interface Opened {
    data class Panel(val tool: Tool) : Opened

    data object QuickSize : Opened
}

/** The tool box at work: the setting its panels share, what is open beside it, and how that is changed. */
internal class BoxAtWork(
    val setting: Setting,
    val opened: Opened?,
    private val outside: TouchesOutside = TouchesOutside(),
    val open: (Opened?) -> Unit,
) {
    val state: DeskState get() = setting.state
    val pens: Pens get() = setting.pens

    /**
     * A tool was touched: it is taken, or if it is in hand already its panel is shown. A touch
     * that has just shut a panel, being outside it, does not show the tool's panel again.
     */
    fun touch(tool: Tool) {
        val asked = toolAfterTouch(tool, state.tool, setting.desk::pick)?.let { Opened.Panel(it) }
        open(asked.takeUnless { outside.shutSomething })
    }

    /**
     * A quick colour was touched: the pen is taken in that colour. Touched again while the pen has
     * that colour, the colour itself can be changed.
     */
    fun touchQuick(index: Int) {
        val color = pens.more.quick[index]
        if (penHas(state, color)) {
            setting.ask(ColorAsked(color, pens.more.recent) { setting.desk.set(quickChanged(pens, index, it)) })
        } else {
            setting.recolor(pens.penType, color)
            setting.desk.pick(Tool.PEN)
            open(null)
        }
    }

    /** The quick size was touched: the pen is taken at that size; touched again, the size can be changed. */
    fun touchQuickSize() {
        val sized = state.tool == Tool.PEN && pens.nibOf(pens.penType).size == pens.more.quickSize
        if (sized) {
            open(Opened.QuickSize.takeUnless { outside.shutSomething })
        } else {
            setting.resize(pens.penType, pens.more.quickSize)
            setting.desk.pick(Tool.PEN)
            open(null)
        }
    }
}

/** Whether the pen is in hand and already has [color], so that touching the colour again is asking to change it. */
internal fun penHas(state: DeskState, color: InkColor): Boolean =
    state.tool == Tool.PEN && state.pens.nibOf(state.pens.penType).color.hex() == color.hex()

/** The pens after the quick colour at [index] was changed to [color]: the pen takes it too, and it is remembered. */
internal fun quickChanged(pens: Pens, index: Int, color: InkColor): Pens =
    pens.with(pens.penType, pens.nibOf(pens.penType).copy(color = color))
        .let { it.copy(more = it.more.withQuick(index, color).chose(color)) }

/** The pens after the quick size was changed: the pen in use takes the size too. */
internal fun quickSized(pens: Pens, size: Int): Pens =
    pens.with(pens.penType, pens.nibOf(pens.penType).copy(size = size))
        .let { it.copy(more = it.more.copy(quickSize = size)) }

/**
 * What touching a tool on the box does. A tool not in hand is taken with [pick]. The tool in hand
 * is not put down: what can be set for it is to be shown, and that tool is returned for it.
 */
internal fun toolAfterTouch(touched: Tool, inHand: Tool, pick: (Tool) -> Unit): Tool? =
    if (touched == inHand) {
        touched.takeIf { it in PANELS }
    } else {
        pick(touched)
        null
    }

/** The colour a tool is set to, shown on its button; null for a tool without one. */
internal fun accentOf(tool: Tool, pens: Pens): Color? = when (tool) {
    Tool.PEN -> Color(pens.nibOf(pens.penType).color.argb)
    Tool.HIGHLIGHTER, Tool.TEXT_HIGHLIGHTER -> Color(pens.nibOf(pens.markerType).color.argb)
    Tool.TAPE -> Color(pens.tape(ONE_SPOT).color.argb)
    Tool.STYLE -> Color(pens.more.style.color.argb)
    else -> null
}

private val ONE_SPOT = listOf(PagePoint(0f, 0f))
