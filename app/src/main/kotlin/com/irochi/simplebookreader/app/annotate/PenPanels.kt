package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PenKind

/** The panel of each tool that has one: a few rows, from top to bottom. Every choice is kept for every book. */
internal val PANELS: Map<Tool, List<@Composable (Setting) -> Unit>> = mapOf(
    Tool.PEN to listOf(
        { PensTop(LineFamily.PEN, it) }, { PenSize(it) }, { PenLines(it) }, { PenSwitches(it) }, { PenAlone(it) },
        { PenColors(it) },
    ),
    Tool.HIGHLIGHTER to listOf(
        { PensTop(LineFamily.MARKER, it) }, { MarkerSize(it) }, { MarkerSwitches(it) }, { MarkerColors(it) },
    ),
    Tool.ERASER to listOf({ EraserTop(it) }, { EraserKinds(it) }, { EraserAll(it) }),
    Tool.SELECT to listOf({ SelectTop(it) }, { SelectPartly(it) }, { SelectAll(it) }),
    Tool.TAPE to listOf(
        { TapeTop(it) }, { TapeSize(it) }, { TapeSwitches(it) }, { TapeFill(it) }, { TapeLooks(it) }, { TapeAll(it) },
    ),
    Tool.STYLE to listOf({ StyleTop(it) }, { StyleColors(it) }),
)

/**
 * The top of the panel of the pens or of the highlighters: the favourite pens, keeping this one
 * as a favourite, making the panel small, and closing it; and under those the pens to choose
 * from, or the favourite pens when those are asked for.
 */
@Composable
internal fun PensTop(family: LineFamily, setting: Setting) {
    val shown = setting.favorites
    PanelTitle(
        name = null,
        onClose = setting.onClose,
        beside = {
            val back = panelLook().chosen.takeIf { shown.value }
            RoundButton(Glyph.KEPT_PENS, R.string.pen_favorites, AnnotateTags.FAVORITES, back) {
                shown.value = !shown.value
            }
            Box(Modifier.width(BETWEEN.dp))
            RoundButton(Glyph.STAR, R.string.pen_favorite_add, AnnotateTags.FAVORITE_ADD) { setting.keepPen(family) }
        },
        far = {
            RoundButton(Glyph.SHRINK, R.string.settings_small, AnnotateTags.SETTINGS_SMALL) {
                setting.small.value = Small.BAR
            }
            Box(Modifier.width(BETWEEN.dp))
        },
    )
    if (shown.value) {
        FavoritePens(setting)
    } else {
        KindRow(Kinds(PenKind.of(family), setting.kindOf(family), setting)) { setting.use(it) }
    }
}

@Composable
private fun PenSize(setting: Setting) {
    val kind = setting.pens.penType
    SizeSlider(setting.pens.nibOf(kind).size, Sliding(R.string.slider_size, AnnotateTags.SIZE)) {
        setting.resize(kind, it)
    }
    if (kind.fades) StrengthSlider(kind, setting)
}

/** How strongly a pen that can mark faintly marks, on a track that shows its colour growing. */
@Composable
internal fun StrengthSlider(kind: PenKind, setting: Setting, upright: Boolean = false) {
    val nib = setting.pens.nibOf(kind)
    val sliding = Sliding(R.string.slider_strength, AnnotateTags.STRENGTH, Color(nib.color.argb), upright)
    SizeSlider(nib.strength, sliding) { setting.strengthen(kind, it) }
}

/** The pens and highlighters that can be set to mark faintly: the pencil and both highlighters. */
internal val PenKind.fades: Boolean get() = this == PenKind.PENCIL || family == LineFamily.MARKER

@Composable
private fun PenLines(setting: Setting) = LineKinds(setting.pens.penType, setting)

@Composable
private fun PenSwitches(setting: Setting) {
    Choice(R.string.tool_straight, AnnotateTags.STRAIGHT, LineFamily.PEN in setting.pens.more.straight) {
        setting.straighten(LineFamily.PEN, it)
    }
}

/**
 * What the pen is to the page beyond what it draws: whether only it draws, whether its touch
 * begins annotating, and whether it is kept from turning pages.
 */
@Composable
private fun PenAlone(setting: Setting) {
    Choice(R.string.annotate_pen_only, AnnotateTags.PEN_ONLY, setting.pens.penOnly, setting::penOnly)
    Choice(R.string.annotate_pen_starts, AnnotateTags.PEN_STARTS, setting.pens.penStarts, setting::penStarts)
    PenKept(setting)
}

/** Whether the pen is kept for writing, so that it turns no page of a book being read. */
@Composable
private fun PenKept(setting: Setting) {
    Choice(R.string.annotate_pen_kept, AnnotateTags.PEN_KEPT, !setting.pens.penTurns, setting::penKept)
}

@Composable
private fun PenColors(setting: Setting) {
    val kind = setting.pens.penType
    PalettePages(setting.paletteOf(kind)) { setting.recolor(kind, it) }
}

private const val BETWEEN = 14
