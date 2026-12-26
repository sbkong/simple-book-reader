package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.Hsv
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.blue
import com.irochi.simplebookreader.domain.annotation.green
import com.irochi.simplebookreader.domain.annotation.hex
import com.irochi.simplebookreader.domain.annotation.hsv
import com.irochi.simplebookreader.domain.annotation.red

/**
 * Lets the reader pick any colour: from a grid of standard ones, or freely by hue and paleness
 * with a slider for darkness. The colour it started from and the one picked are shown side by
 * side with their numbers. Nothing changes until "done".
 */
@Composable
fun ColorPicker(asked: ColorAsked, onClose: () -> Unit) {
    var picked by remember(asked) { mutableStateOf(asked.from) }
    var free by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(28.dp), modifier = Modifier.appearing().testTag(AnnotateTags.PICKER)) {
            // On a small screen the picker is taller than the screen, so it scrolls.
            val room = Modifier.verticalScroll(rememberScrollState()).padding(20.dp).width(PICKER.dp)
            Column(room, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!free, { free = false }, { Text(stringResource(R.string.picker_standard)) })
                    val custom = Modifier.testTag(AnnotateTags.PICKER_FREE)
                    FilterChip(free, { free = true }, { Text(stringResource(R.string.picker_custom)) }, custom)
                }
                if (free) FreeColors(picked) { picked = it } else SwatchGrid(picked) { picked = it }
                Numbers(asked.from, picked)
                Text(stringResource(R.string.picker_recent), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    asked.recent.take(RECENT_SHOWN).forEach { color ->
                        ColorDot(color, chosen = false) { picked = color }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClose) { Text(stringResource(R.string.picker_cancel)) }
                    TextButton(
                        onClick = {
                            asked.onPicked(picked)
                            onClose()
                        },
                        modifier = Modifier.testTag(AnnotateTags.PICKER_DONE),
                    ) { Text(stringResource(R.string.picker_done)) }
                }
            }
        }
    }
}

/** The grid of standard colours. The one picked has a white frame. */
@Composable
private fun SwatchGrid(picked: InkColor, onPick: (InkColor) -> Unit) {
    val rows = remember { Palettes.swatches() }
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).testTag(AnnotateTags.PICKER_GRID).pointerInput(Unit) {
            detectTapGestures { spot -> onPick(swatchAt(rows, spot, size)) }
        },
    ) {
        val cell = Size(size.width / rows.first().size, size.height / rows.size)
        rows.forEachIndexed { row, colors ->
            colors.forEachIndexed { column, color ->
                val corner = Offset(column * cell.width, row * cell.height)
                drawRect(Color(color.argb), corner, cell)
                if (color == picked) drawRect(Color.White, corner, cell, style = Stroke(FRAME))
            }
        }
    }
}

/** The standard colour under a spot of the grid's picture. */
internal fun swatchAt(rows: List<List<InkColor>>, spot: Offset, picture: IntSize): InkColor {
    val row = (spot.y / picture.height * rows.size).toInt().coerceIn(0, rows.lastIndex)
    val column = (spot.x / picture.width * rows[row].size).toInt().coerceIn(0, rows[row].lastIndex)
    return rows[row][column]
}

/** Any colour: across the field is the hue, down it the colour grows from white to full; the slider darkens it. */
@Composable
private fun FreeColors(picked: InkColor, onPick: (InkColor) -> Unit) {
    val now = picked.hsv()
    Canvas(
        Modifier.fillMaxWidth().height(FIELD.dp).clip(RoundedCornerShape(8.dp)).testTag(AnnotateTags.PICKER_FIELD)
            .pointerInput(now.value) {
                detectTapGestures { spot -> onPick(colorAt(spot, size, now.value)) }
            }
            .pointerInput(now.value) {
                detectDragGestures { change, _ -> onPick(colorAt(change.position, size, now.value)) }
            },
    ) {
        drawRect(Brush.horizontalGradient(HUES))
        drawRect(Brush.verticalGradient(listOf(Color.White, Color.Transparent)))
        val at = Offset(now.hue / WHEEL * size.width, now.saturation * size.height)
        drawCircle(Color.White, MARK, at, style = Stroke(FRAME))
    }
    Darkness(now, onPick)
}

/** How dark the colour is, from black at the left to the full colour at the right. */
@Composable
private fun Darkness(now: Hsv, onPick: (InkColor) -> Unit) {
    val handle = remember { SliderState(now.value) }
    SideEffect { if (!handle.isDragging) handle.value = now.value }
    Slider(
        state = handle,
        onValueChange = {
            handle.value = it
            onPick(now.copy(value = it).color())
        },
        modifier = Modifier.testTag(AnnotateTags.PICKER_DARKNESS),
    )
}

/**
 * The colour at a spot of the field of all colours, as dark as [value] makes it. Starting from a
 * colour that is nearly black, the colour picked is taken at full brightness: otherwise every
 * colour of the field would come out black and the field would seem not to work.
 */
internal fun colorAt(spot: Offset, picture: IntSize, value: Float): InkColor {
    val hue = (spot.x / picture.width).coerceIn(0f, 1f) * WHEEL
    val saturation = (spot.y / picture.height).coerceIn(0f, 1f)
    val bright = if (value < NEARLY_BLACK) 1f else value
    return Hsv(hue.coerceAtMost(ALMOST_ROUND), saturation, bright).color()
}

/** The colour started from and the one picked, side by side, and the picked one in numbers. */
@Composable
private fun Numbers(from: InkColor, picked: InkColor) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.clip(RoundedCornerShape(8.dp))) {
            Box(Modifier.size(SAMPLE.dp).background(Color(from.argb)))
            Box(Modifier.size(SAMPLE.dp).background(Color(picked.argb)).testTag(AnnotateTags.PICKER_NEW))
        }
        Number(R.string.picker_code, "#" + picked.hex(), AnnotateTags.PICKER_CODE)
        Number(R.string.picker_red, picked.red.toString(), null)
        Number(R.string.picker_green, picked.green.toString(), null)
        Number(R.string.picker_blue, picked.blue.toString(), null)
    }
}

@Composable
private fun Number(name: Int, value: String, tag: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(name), style = MaterialTheme.typography.labelSmall)
        Text(value, if (tag == null) Modifier else Modifier.testTag(tag))
    }
}

private val HUES = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
private const val WHEEL = 360f
private const val ALMOST_ROUND = 359.9f
private const val NEARLY_BLACK = 0.2f
private const val PICKER = 320
private const val FIELD = 200
private const val SAMPLE = 36
private const val FRAME = 3f
private const val MARK = 12f
private const val RECENT_SHOWN = 5
