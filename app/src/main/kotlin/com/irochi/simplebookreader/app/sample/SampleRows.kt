package com.irochi.simplebookreader.app.sample

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.Numbers
import com.irochi.simplebookreader.app.annotate.SizeSlider
import com.irochi.simplebookreader.app.annotate.Sliding
import com.irochi.simplebookreader.app.common.ChoiceRow
import com.irochi.simplebookreader.app.common.Chosen
import com.irochi.simplebookreader.app.common.GroupHeading
import com.irochi.simplebookreader.app.common.LocalMarkingChanged
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.app.common.RowNote
import com.irochi.simplebookreader.app.common.SwitchRow
import com.irochi.simplebookreader.app.common.Switched
import com.irochi.simplebookreader.app.common.Tokens
import com.irochi.simplebookreader.app.common.markedIf

/** The rows of the settings, as a book's own layout is chosen: as they are, or as [proposed]. */
@Composable
internal fun SettingsRows(proposed: Boolean, tried: Tried) {
    Column(Modifier.width(ROWS_WIDE.dp)) {
        Named(R.string.sample_rows)
        val edge = MaterialTheme.colorScheme.outlineVariant
        Surface(Modifier.border(1.dp, edge, MaterialTheme.shapes.small), shape = MaterialTheme.shapes.small) {
            Column(Modifier.padding(vertical = 8.dp)) { if (proposed) RowsProposed(tried) else RowsAsTheyAre(tried) }
        }
    }
}

/** A tick before what is chosen, and a tint behind what is not as it comes. */
@Composable
private fun RowsAsTheyAre(tried: Tried) {
    CompositionLocalProvider(LocalMarkingChanged provides true) {
        VIEWS.forEachIndexed { at, name ->
            val chosen = at == tried.view
            MenuChoice(name, Chosen(chosen, changed = chosen && at != 0)) { tried.view = at }
        }
        HorizontalDivider()
        MenuChoice(R.string.view_cover_alone, Chosen(tried.coverAlone, !tried.coverAlone)) {
            tried.coverAlone = !tried.coverAlone
        }
        MenuChoice(R.string.view_crop_margins, Chosen(tried.cropped, tried.cropped)) { tried.cropped = !tried.cropped }
        HorizontalDivider()
        val marked = Modifier.fillMaxWidth().markedIf(tried.strength != FULL)
        Text(stringResource(R.string.bar_strength_above), marked.padding(horizontal = 16.dp, vertical = 8.dp))
        Strength(tried)
    }
}

/** A filled ground under what is chosen, a word by what things come as, and switches for what is on or off. */
@Composable
private fun RowsProposed(tried: Tried) {
    GroupHeading(stringResource(R.string.settings_tab_view))
    ViewsProposed(tried)
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    SwitchesProposed(tried)
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    GroupHeading(stringResource(R.string.settings_tab_look))
    val named = Modifier.padding(horizontal = Tokens.EDGE.dp, vertical = 8.dp)
    Text(stringResource(R.string.bar_strength_above), named, style = MaterialTheme.typography.bodyLarge)
    Strength(tried)
    RowNote(stringResource(R.string.view_for_book))
}

/** The ways of showing pages. Books come with the first; that is said only while another is chosen. */
@Composable
private fun ViewsProposed(tried: Tried) {
    VIEWS.forEachIndexed { at, name ->
        ChoiceRow(stringResource(name), chosen = at == tried.view, comes = tried.saysFirstComes(at)) { tried.view = at }
    }
}

/** What is on or off: the cover comes alone, and margins come left as they are. */
@Composable
private fun SwitchesProposed(tried: Tried) {
    val cover = Switched(tried.coverAlone, comes = true)
    SwitchRow(stringResource(R.string.view_cover_alone), cover) { tried.coverAlone = it }
    val margins = Switched(tried.cropped, comes = false)
    SwitchRow(stringResource(R.string.view_crop_margins), margins) { tried.cropped = it }
}

/** The slider both looks have, in the colours of whichever look is shown. */
@Composable
private fun Strength(tried: Tried) {
    val strengths = Numbers(FAINTEST..FULL, STEP, live = true, comes = FULL)
    SizeSlider(tried.strength, Sliding(R.string.slider_strength, "sample-strength", through = strengths)) {
        tried.strength = it
    }
}

private val VIEWS = listOf(R.string.view_single, R.string.view_spread, R.string.view_continuous)
private const val ROWS_WIDE = 400
private const val FAINTEST = 20
private const val FULL = 100
private const val STEP = 5
