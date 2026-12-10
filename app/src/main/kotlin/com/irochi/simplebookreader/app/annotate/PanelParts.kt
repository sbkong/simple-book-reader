package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.Nib
import kotlin.math.roundToInt

/** The top of a panel: what it is for, anything it offers beside that, and the button that closes it. */
@Composable
internal fun PanelTitle(name: Int?, onClose: () -> Unit, beside: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (name != null) Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
        beside()
        Box(Modifier.weight(1f))
        IconButton(onClose, Modifier.testTag(AnnotateTags.SETTINGS_CLOSE)) {
            Icon(Icons.Filled.Close, stringResource(R.string.settings_close))
        }
    }
}

/** Something that is on or off. */
@Composable
internal fun Choice(name: Int, tag: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(name), Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = on, onCheckedChange = null)
    }
}

/** One of several ways a tool can work, of which one is chosen. It may carry a small picture. */
internal class Way(
    val name: Int,
    val tag: String,
    val chosen: Boolean,
    val glyph: Glyph? = null,
    val onChoose: () -> Unit,
)

@Composable
internal fun Ways(ways: List<Way>) {
    ways.forEach { way ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(way.chosen, role = Role.RadioButton, onClick = way.onChoose)
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .testTag(way.tag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = way.chosen, onClick = null, modifier = Modifier.padding(12.dp))
            way.glyph?.let { ToolGlyph(it, modifier = Modifier.padding(end = 12.dp).size(GLYPH.dp)) }
            Text(stringResource(way.name))
        }
    }
}

/** Something done at once and for the whole page, set off from the choices above it by a line. */
@Composable
internal fun Deed(name: Int, tag: String, onDo: () -> Unit) {
    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
    TextButton(onDo, Modifier.fillMaxWidth().testTag(tag)) {
        Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
    }
}

/** What a slider is for and how it is found: its name for screen readers, and its tag for tests. */
internal class Sliding(val name: Int, val tag: String)

/**
 * A size or a strength from 1 to 100, set by sliding or a step at a time with the buttons at its
 * ends. The number rides on the thumb. [onChange] is told once the finger lets go, or at each
 * step, so that one change of setting is made of one slide.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SizeSlider(value: Int, sliding: Sliding, onChange: (Int) -> Unit) {
    val range = Nib.SIZES.first.toFloat()..Nib.SIZES.last.toFloat()
    val handle = remember(value) { SliderState(value.toFloat(), NO_STEPS, range) }
    val name = stringResource(sliding.name)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        StepButton("\u2212", sliding.tag + LESS) { onChange(stepped(value, -1)) }
        Slider(
            state = handle,
            onValueChange = { handle.value = it },
            onValueChangeFinished = { onChange(handle.value.roundToInt()) },
            modifier = Modifier.weight(1f).testTag(sliding.tag).semantics { contentDescription = name },
            thumb = { Thumb(it.value.roundToInt()) },
        )
        StepButton("+", sliding.tag + MORE) { onChange(stepped(value, 1)) }
    }
}

@Composable
private fun StepButton(sign: String, tag: String, onStep: () -> Unit) {
    TextButton(onStep, Modifier.width(STEP_BUTTON.dp).testTag(tag)) { Text(sign) }
}

/** One step up or down from [value], never past either end. */
internal fun stepped(value: Int, by: Int): Int = (value + by).coerceIn(Nib.SIZES)

@Composable
private fun Thumb(value: Int) {
    Surface(shape = CircleShape, shadowElevation = 2.dp, modifier = Modifier.size(THUMB.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(value.toString(), style = MaterialTheme.typography.labelMedium)
        }
    }
}

internal const val LESS = "-less"
internal const val MORE = "-more"
private const val NO_STEPS = 0
private const val STEP_BUTTON = 44
private const val THUMB = 34
