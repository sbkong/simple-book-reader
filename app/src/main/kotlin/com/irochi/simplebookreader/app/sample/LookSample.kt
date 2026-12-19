package com.irochi.simplebookreader.app.sample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.LocalLookChoice
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.LocalProposedLook
import com.irochi.simplebookreader.app.common.colorsFor
import com.irochi.simplebookreader.domain.reading.Paper

/**
 * Whether the sample of the app's look is offered: a screen for whoever is shaping the app to
 * compare how its parts look now with how they are proposed to look. Not for a reader of books.
 */
val LocalSampleOffered = staticCompositionLocalOf { false }

/** The button that opens the sample of the app's look, where that is offered. */
@Composable
fun SampleButton() {
    if (!LocalSampleOffered.current) return
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({ open = true }, Modifier.testTag(BookTags.LOOK_SAMPLE)) { Text(stringResource(R.string.sample_open)) }
    if (open) LookSample { open = false }
}

/**
 * The same few parts of the app, as they are and as they are proposed to be, one or the other
 * at the reader's choice, on any of the three papers: the rows of the settings, a tool's window,
 * the tool box, a list of a book's panel and a menu. Nothing chosen on the parts is kept. The
 * look chosen here is the one the whole app is then shown in, where the app lets it be chosen,
 * so that every screen can be tried in it; the paper is tried here alone.
 */
@Composable
internal fun LookSample(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val whole = LocalLookChoice.current
        var here by rememberSaveable { mutableStateOf(true) }
        val proposed = whole?.proposed ?: here
        val onLook: (Boolean) -> Unit = { whole?.onChoose?.invoke(it) ?: run { here = it } }
        // It opens on the paper the app has, and tries the others without changing that.
        val the = LocalPaper.current
        var paper by rememberSaveable { mutableStateOf(the) }
        val tried = remember { Tried() }
        MaterialTheme(colorScheme = colorsFor(paper)) {
            // Every part here is drawn by the app's own code, in the look that is chosen.
            CompositionLocalProvider(LocalPaper provides paper, LocalProposedLook provides proposed) {
                Surface(Modifier.fillMaxSize().testTag(BookTags.LOOK_SAMPLE_SCREEN)) {
                    Column {
                        SampleTop(Which(proposed, paper, onLook, { paper = it }), onClose)
                        HorizontalDivider()
                        Pieces(proposed, tried)
                    }
                }
            }
        }
    }
}

/** Which look is shown and on which paper, and how either is chosen otherwise. */
private class Which(
    val proposed: Boolean,
    val paper: Paper,
    val onLook: (Boolean) -> Unit,
    val onPaper: (Paper) -> Unit,
)

/** The way back, and the two things to choose: the look as it is or as proposed, and the paper. */
@Composable
private fun SampleTop(which: Which, onClose: () -> Unit) {
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClose) { Icon(LineIcons.Back, stringResource(R.string.settings_back)) }
        Text(stringResource(R.string.sample_open), style = MaterialTheme.typography.titleLarge)
    }
    Row(Modifier.padding(horizontal = 8.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        Picked(R.string.sample_as_is, BookTags.LOOK_AS_IS, !which.proposed) { which.onLook(false) }
        Picked(R.string.sample_to_be, BookTags.LOOK_TO_BE, which.proposed) { which.onLook(true) }
    }
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    val told = Modifier.padding(horizontal = 16.dp)
    Text(stringResource(R.string.sample_whole_app), told, color = faint, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.padding(horizontal = 8.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        PAPERS.forEach { (paper, name) -> Picked(name, null, which.paper == paper) { which.onPaper(paper) } }
    }
}

/** One of a few things to pick, with a round button before its name. */
@Composable
private fun Picked(name: Int, tag: String?, picked: Boolean, onPick: () -> Unit) {
    val touched = Modifier.selectable(picked, role = Role.RadioButton, onClick = onPick)
    Row(
        (if (tag == null) touched else touched.testTag(tag)).padding(end = 20.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = picked, onClick = null, modifier = Modifier.padding(8.dp))
        Text(stringResource(name), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The parts shown, side by side where the screen is wide enough and one under another where it is not. */
@Composable
private fun Pieces(proposed: Boolean, tried: Tried) {
    BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val apart = Arrangement.spacedBy(28.dp)
        if (maxWidth >= WIDE.dp) {
            Row(Modifier.padding(20.dp), horizontalArrangement = apart) {
                SettingsRows(proposed, tried)
                Column(verticalArrangement = apart) {
                    ToolWindow(tried)
                    ToolPlate(tried)
                }
                Column(verticalArrangement = apart) {
                    PanelList(tried)
                    MenuRows(tried)
                }
            }
        } else {
            Column(Modifier.padding(20.dp), verticalArrangement = apart) {
                SettingsRows(proposed, tried)
                ToolWindow(tried)
                ToolPlate(tried)
                PanelList(tried)
                MenuRows(tried)
            }
        }
    }
}

/** What a part of the sample is, written over it. */
@Composable
internal fun Named(name: Int) {
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.labelLarge
    Text(stringResource(name), Modifier.padding(bottom = 8.dp), color = faint, style = small)
}

private val PAPERS = listOf(
    Paper.LIGHT to R.string.theme_light,
    Paper.DARK to R.string.theme_dark,
    Paper.SEPIA to R.string.theme_sepia,
)

private const val WIDE = 1000
