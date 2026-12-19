package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.Numbers
import com.irochi.simplebookreader.app.annotate.SizeSlider
import com.irochi.simplebookreader.app.annotate.Sliding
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
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        StrengthSlider(R.string.bar_strength_above, BookTags.BAR_STRENGTH, now.above) {
            choice.onStrengths(now.copy(above = it))
        }
        StrengthSlider(R.string.bar_strength_below, BookTags.BAR_STRENGTH_BELOW, now.below) {
            choice.onStrengths(now.copy(below = it))
        }
    }
}

/**
 * One strength with its name over a slider that sets it, and is seen setting it while it is slid.
 * The percent is on the slider's thumb, and the full strength it comes at is marked on its track.
 */
@Composable
private fun StrengthSlider(@StringRes label: Int, tag: String, strength: BarStrength, onSet: (BarStrength) -> Unit) {
    Text(stringResource(label), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
    val strengths = Numbers(BarStrength.FAINTEST..FULL, STEP, live = true, comes = FULL)
    val sliding = Sliding(R.string.slider_strength, tag, through = strengths)
    SizeSlider(strength.percent, sliding) { onSet(BarStrength(it)) }
}

private const val FULL = 100
private const val STEP = 5
