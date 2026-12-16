package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.irochi.simplebookreader.app.R

/**
 * The settings, on a screen of their own over whatever was open: a tab for each kind of setting,
 * and beside the choices a sample that changes as they are made. Every choice is kept at once;
 * going back shows the book or the library as it was left.
 */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag(BookTags.SETTINGS_SCREEN)) {
            val tabs = settingsTabs()
            var chosen by rememberSaveable { mutableIntStateOf(0) }
            val tabbed = Tabbed(tabs, chosen.coerceIn(tabs.indices)) { chosen = it }
            BoxWithConstraints { SettingsLaidOut(tabbed, wide = maxWidth >= WIDE.dp, onClose) }
        }
    }
}

/** The tabs, the one shown, and how another is chosen. */
private class Tabbed(val tabs: List<SettingsTab>, val at: Int, val onChoose: (Int) -> Unit) {
    val shown: SettingsTab get() = tabs[at]
}

/**
 * The choices and the sample: side by side where there is room for both, as on a tablet held on
 * its side, and otherwise the sample over the choices.
 */
@Composable
private fun SettingsLaidOut(tabbed: Tabbed, wide: Boolean, onClose: () -> Unit) {
    if (wide) {
        Row {
            Choices(tabbed, onClose, Modifier.width(SIDE.dp).fillMaxHeight())
            Sample(tabbed.shown, Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column {
            Sample(tabbed.shown, Modifier.fillMaxWidth().height(SAMPLE_OVER.dp))
            Choices(tabbed, onClose, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** The way back, the tabs, and under them the choices of the tab that is shown. */
@Composable
private fun Choices(tabbed: Tabbed, onClose: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        Row(Modifier.height(TITLE.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose, Modifier.testTag(BookTags.SETTINGS_CLOSE)) {
                Icon(LineIcons.Back, stringResource(R.string.settings_back))
            }
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge)
        }
        PrimaryScrollableTabRow(selectedTabIndex = tabbed.at, edgePadding = 8.dp) {
            tabbed.tabs.forEachIndexed { position, tab ->
                Tab(
                    selected = position == tabbed.at,
                    onClick = { tabbed.onChoose(position) },
                    text = { Text(stringResource(tab.label)) },
                    modifier = Modifier.testTag(BookTags.settingsTab(tab.name)),
                )
            }
        }
        val scrolled = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
        Column(scrolled, content = tabbed.shown.choices)
    }
}

/** The sample of the tab that is shown, on a ground a little apart from the choices. */
@Composable
private fun Sample(tab: SettingsTab, modifier: Modifier) {
    Surface(modifier.testTag(BookTags.SETTINGS_SAMPLE), color = MaterialTheme.colorScheme.surfaceContainer) {
        val room = Modifier.fillMaxSize().padding(SAMPLE_EDGE.dp)
        Box(room, contentAlignment = Alignment.Center, content = tab.sample)
    }
}

private const val WIDE = 700
private const val SIDE = 400
private const val SAMPLE_OVER = 170
private const val SAMPLE_EDGE = 16
private const val TITLE = 56
