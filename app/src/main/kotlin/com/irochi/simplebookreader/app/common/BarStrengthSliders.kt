package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.BarStrength

/**
 * How strongly what floats over a book shows, set on two sliders: one for what floats along the
 * top, one for what floats along the bottom. Each follows its slider while it is dragged, so the
 * reader sees what is chosen. Absent where no choice is offered.
 */
@Composable
internal fun BarStrengths() {
    val choice = LocalBarsChoice.current ?: return
    val now = choice.strengths
    HorizontalDivider()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).width(STRENGTH_WIDE.dp)) {
        StrengthSlider(R.string.bar_strength_above, BookTags.BAR_STRENGTH, now.above) {
            choice.onStrengths(now.copy(above = it))
        }
        StrengthSlider(R.string.bar_strength_below, BookTags.BAR_STRENGTH_BELOW, now.below) {
            choice.onStrengths(now.copy(below = it))
        }
    }
}

/** One strength with its name and percent over a slider that sets it. */
@Composable
private fun StrengthSlider(@StringRes label: Int, tag: String, strength: BarStrength, onSet: (BarStrength) -> Unit) {
    Text(stringResource(label, strength.percent))
    // One handle and one answer for as long as the menu is open: new ones would end a drag under way.
    val faintest = BarStrength(BarStrength.FAINTEST).share
    val handle = remember { SliderState(strength.share, NO_STEPS, faintest..1f) }
    val tell by rememberUpdatedState(onSet)
    val onChange = remember(handle) {
        { to: Float ->
            handle.value = to
            tell(BarStrength.ofShare(to))
        }
    }
    Slider(handle, onValueChange = onChange, modifier = Modifier.testTag(tag))
}

private const val STRENGTH_WIDE = 220
private const val NO_STEPS = 0
