package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PenKind

/** The panel of each tool that has one: a few rows, from top to bottom. Every choice is kept for every book. */
internal val PANELS: Map<Tool, List<@Composable (Setting) -> Unit>> = mapOf(
    Tool.PEN to listOf({ PenTop(it) }, { PenKinds(it) }, { PenSize(it) }, { PenSwitches(it) }, { PenColors(it) }),
    Tool.HIGHLIGHTER to listOf(
        { MarkerTop(it) }, { MarkerSize(it) }, { MarkerStrength(it) }, { MarkerSwitches(it) }, { MarkerColors(it) },
    ),
    Tool.ERASER to listOf({ EraserTop(it) }, { EraserKinds(it) }, { EraserAll(it) }),
    Tool.SELECT to listOf({ SelectTop(it) }, { SelectPartly(it) }, { SelectAll(it) }),
    Tool.TAPE to listOf(
        { TapeTop(it) }, { TapeSize(it) }, { TapeSwitches(it) }, { TapeFill(it) }, { TapeLooks(it) }, { TapeAll(it) },
    ),
    Tool.STYLE to listOf({ StyleTop(it) }, { StyleColors(it) }),
)

/** The top of the pen's panel: the favourite pens, keeping this pen as one, and closing. */
@Composable
private fun PenTop(setting: Setting) {
    PanelTitle(null, setting.onClose) {
        val shown = setting.favorites
        IconToggleButton(shown.value, { shown.value = it }, Modifier.testTag(AnnotateTags.FAVORITES)) {
            Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.pen_favorites))
        }
        IconButton(setting::keepPen, Modifier.testTag(AnnotateTags.FAVORITE_ADD)) {
            Icon(Icons.Filled.Star, stringResource(R.string.pen_favorite_add))
        }
    }
}

/** The kinds of pen to choose from, or the favourite pens when those are asked for. */
@Composable
private fun PenKinds(setting: Setting) {
    if (setting.favorites.value) {
        FavoritePens(setting)
    } else {
        KindRow(Kinds(PenKind.of(LineFamily.PEN), setting.pens.penType, setting)) {
            setting.desk.set(setting.pens.copy(penType = it))
        }
    }
}

@Composable
private fun PenSize(setting: Setting) {
    val kind = setting.pens.penType
    SizeSlider(setting.pens.nibOf(kind).size, Sliding(R.string.slider_size, AnnotateTags.SIZE)) {
        setting.resize(kind, it)
    }
}

@Composable
private fun PenSwitches(setting: Setting) {
    Choice(R.string.tool_straight, AnnotateTags.STRAIGHT, LineFamily.PEN in setting.pens.more.straight) {
        setting.straighten(LineFamily.PEN, it)
    }
    Choice(R.string.annotate_pen_only, AnnotateTags.PEN_ONLY, setting.pens.penOnly, setting::penOnly)
}

@Composable
private fun PenColors(setting: Setting) {
    val kind = setting.pens.penType
    PalettePages(setting.paletteOf(kind)) { setting.recolor(kind, it) }
}
