package com.irochi.simplebookreader.app.settings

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.irochi.simplebookreader.app.PenKeptFromGoingBack
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.Licenses
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.LocalWithinSettings
import com.irochi.simplebookreader.app.common.PenHabit

/**
 * The settings, on a screen of their own over whatever was open: a tab for each kind of setting,
 * and beside the choices the app's sample book, open in the reader itself, on which every choice
 * is seen and tried at once. Every choice is kept at once; going back shows the book or the
 * library as it was left.
 */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // The settings are a window of their own, so the pen is kept from going back here as in the app.
        val kept = PenHabit.KEPT_FROM_GOING_BACK in LocalPenChoice.current?.chosen.orEmpty()
        PenKeptFromGoingBack(kept) {
            Surface(Modifier.fillMaxSize().testTag(BookTags.SETTINGS_SCREEN)) {
                val beside = remember { Beside() }
                val tabs = settingsTabs(beside)
                var chosen by rememberSaveable { mutableIntStateOf(0) }
                val tabbed = Tabbed(tabs, chosen.coerceIn(tabs.indices)) {
                    chosen = it
                    beside.licences = false
                }
                BoxWithConstraints { SettingsLaidOut(Shown(tabbed, beside, onClose), wide = maxWidth >= WIDE.dp) }
            }
        }
    }
}

/** What the choices ask of what stands beside them. */
internal class Beside {
    /** Goes up when a choice is best seen by a page turning: the sample book then turns one. */
    var turns by mutableIntStateOf(0)

    /** The licences are read where the sample book stands, until they are left. */
    var licences by mutableStateOf(false)
}

/** The tabs, the one shown, and how another is chosen. */
private class Tabbed(val tabs: List<SettingsTab>, val at: Int, val onChoose: (Int) -> Unit) {
    val shown: SettingsTab get() = tabs[at]
}

/** Everything the screen shows: the tabs, what stands beside them, and the way out. */
private class Shown(val tabbed: Tabbed, val beside: Beside, val onClose: () -> Unit)

/**
 * The choices and the sample book: side by side where there is room for both, as on a tablet,
 * and otherwise the book over the choices.
 */
@Composable
private fun SettingsLaidOut(shown: Shown, wide: Boolean) {
    if (wide) {
        Row {
            Choices(shown.tabbed, shown.onClose, Modifier.width(SIDE.dp).fillMaxHeight())
            BesideTheChoices(shown, Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column {
            BesideTheChoices(shown, Modifier.fillMaxWidth().weight(BOOK_SHARE))
            Choices(shown.tabbed, shown.onClose, Modifier.fillMaxWidth().weight(1f - BOOK_SHARE))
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
        // No tab is made wider than its name needs, so that on a tablet all of them are in sight at once.
        PrimaryScrollableTabRow(selectedTabIndex = tabbed.at, edgePadding = 4.dp, minTabWidth = 0.dp) {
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

/**
 * What stands beside the choices, on a ground a little apart from them: the sample book, or the
 * licences while those are read. The sample book has no button for the settings: these are they.
 */
@Composable
private fun BesideTheChoices(shown: Shown, modifier: Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainer) {
        Surface(Modifier.fillMaxSize().padding(BOOK_EDGE.dp), shape = MaterialTheme.shapes.medium) {
            if (shown.beside.licences) {
                Licenses { shown.beside.licences = false }
            } else {
                CompositionLocalProvider(LocalWithinSettings provides true) {
                    SampleBook(shown.beside.turns, shown.onClose)
                }
            }
        }
    }
}

private const val WIDE = 700
private const val SIDE = 400
private const val BOOK_SHARE = 0.5f
private const val BOOK_EDGE = 12
private const val TITLE = 56
