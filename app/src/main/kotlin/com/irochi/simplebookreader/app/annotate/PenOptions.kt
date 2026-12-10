package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.MarkerColor
import com.irochi.simplebookreader.domain.annotation.PenColor
import com.irochi.simplebookreader.domain.annotation.PenWidth
import com.irochi.simplebookreader.domain.annotation.Pens

/** One thing the reader can choose: a colour or a thickness. [pick] gives what choosing it makes. */
class Option<T>(val name: Int, val tag: String, val chosen: Boolean, val look: OptionLook, val pick: () -> T)

/** One thing the reader can set the tool in hand to. */
typealias PenOption = Option<Pens>

/** How an option is drawn: a dot of its colour, or a dark dot as large as the line is thick. */
class OptionLook(val argb: Int?, val dotDp: Int)

/**
 * What can be set for the tool in hand, each with the pens as they would be after choosing it.
 * Only the pen and the highlighter have anything to set.
 */
fun penOptions(tool: Tool, pens: Pens): List<PenOption> = when (tool) {
    Tool.PEN -> solidOptions(Chosen(pens.penColor, pens.penWidth), pens::withPenColor) { pens.copy(penWidth = it) }
    Tool.TAPE -> solidOptions(
        Chosen(pens.more.tapeColor, pens.more.tapeWidth),
        { pens.copy(more = pens.more.copy(tapeColor = it)) },
        { pens.copy(more = pens.more.copy(tapeWidth = it)) },
    )
    Tool.STYLE -> solidOptions(
        Chosen(pens.more.styleColor, pens.more.styleWidth),
        { pens.copy(more = pens.more.copy(styleColor = it)) },
        { pens.copy(more = pens.more.copy(styleWidth = it)) },
    )
    Tool.HIGHLIGHTER -> MarkerColor.entries.map { color ->
        // Shown at full strength: the see-through colour would hardly show on the bar.
        val shown = color.argb or OPAQUE
        colorOption(MARKER_COLORS.getValue(color), color.name, pens.markerColor == color, shown) {
            pens.copy(markerColor = color)
        }
    } + PenWidth.entries.map { width ->
        widthOption(width, pens.markerWidth == width) { pens.copy(markerWidth = width) }
    }
    else -> emptyList()
}

/** The colour and thickness a tool is set to. */
internal class Chosen(val color: PenColor?, val width: PenWidth?)

/** The solid colours and the thicknesses to choose from, each with what choosing it gives. */
internal fun <T> solidOptions(now: Chosen, withColor: (PenColor) -> T, withWidth: (PenWidth) -> T): List<Option<T>> =
    PenColor.entries.map { color ->
        val look = OptionLook(color.argb, COLOR_DOT)
        Option(PEN_COLORS.getValue(color), AnnotateTags.color(color.name), now.color == color, look) {
            withColor(color)
        }
    } + PenWidth.entries.map { width ->
        val look = OptionLook(null, WIDTH_DOTS.getValue(width))
        Option(WIDTHS.getValue(width), AnnotateTags.width(width.name), now.width == width, look) { withWidth(width) }
    }

private fun colorOption(label: Int, name: String, chosen: Boolean, argb: Int, pick: () -> Pens) =
    Option(label, AnnotateTags.color(name), chosen, OptionLook(argb, COLOR_DOT), pick)

private fun widthOption(width: PenWidth, chosen: Boolean, pick: () -> Pens) =
    Option(
        WIDTHS.getValue(width),
        AnnotateTags.width(width.name),
        chosen,
        OptionLook(null, WIDTH_DOTS.getValue(width)),
        pick,
    )

/** A row of colours and thicknesses to choose from. */
@Composable
fun <T> OptionsRow(options: List<Option<T>>, onChoose: (T) -> Unit) {
    if (options.isEmpty()) return
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option -> OptionDot(option) { onChoose(option.pick()) } }
    }
}

@Composable
private fun <T> OptionDot(option: Option<T>, onPick: () -> Unit) {
    val name = stringResource(option.name)
    val ring = if (option.chosen) MaterialTheme.colorScheme.primary else Color.Transparent
    val fill = option.look.argb?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .size(TOUCH.dp)
            .border(2.dp, ring, CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onPick)
            .testTag(option.tag)
            .semantics {
                contentDescription = name
                selected = option.chosen
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(option.look.dotDp.dp).clip(CircleShape).background(fill))
    }
}

private val PEN_COLORS = mapOf(
    PenColor.BLACK to R.string.color_black,
    PenColor.RED to R.string.color_red,
    PenColor.BLUE to R.string.color_blue,
    PenColor.GREEN to R.string.color_green,
    PenColor.ORANGE to R.string.color_orange,
    PenColor.PURPLE to R.string.color_purple,
)

private val MARKER_COLORS = mapOf(
    MarkerColor.YELLOW to R.string.color_yellow,
    MarkerColor.GREEN to R.string.color_green,
    MarkerColor.BLUE to R.string.color_blue,
    MarkerColor.PINK to R.string.color_pink,
    MarkerColor.ORANGE to R.string.color_orange,
    MarkerColor.PURPLE to R.string.color_purple,
)

private val WIDTHS = mapOf(
    PenWidth.THIN to R.string.width_thin,
    PenWidth.MEDIUM to R.string.width_medium,
    PenWidth.THICK to R.string.width_thick,
)

private const val THIN_DOT = 6
private const val MEDIUM_DOT = 12
private const val THICK_DOT = 20
private val WIDTH_DOTS = mapOf(
    PenWidth.THIN to THIN_DOT,
    PenWidth.MEDIUM to MEDIUM_DOT,
    PenWidth.THICK to THICK_DOT,
)

private const val OPAQUE = 0xFF000000.toInt()
private const val COLOR_DOT = 24
private const val TOUCH = 36
