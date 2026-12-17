package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BarStrengths
import com.irochi.simplebookreader.app.common.FullScreenRow
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.LocalQuickChoice
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.PenHabitRow
import com.irochi.simplebookreader.app.common.QuickChoice
import com.irochi.simplebookreader.app.common.ThemeRows
import com.irochi.simplebookreader.app.common.TurnRows
import com.irochi.simplebookreader.app.common.habitOf
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.app.reader.QuickRows
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.QuickSettings

/**
 * The tabs of the settings: how the app looks, how pages are turned, the ways of the pen, how the
 * book being read is laid out, what is in the menu of quick settings, and about the app. A tab is
 * there only where its choice is offered: the book's layout only where a book is being read.
 */
@Composable
internal fun settingsTabs(beside: Beside): List<SettingsTab> = listOfNotNull(
    SettingsTab(R.string.settings_tab_look, "look") { LookChoices() },
    LocalTurnChoice.current?.let {
        // The sample book turns a page each time an effect is chosen, the one in effect too.
        SettingsTab(R.string.settings_tab_turn, "turn") { TurnRows { beside.turns++ } }
    },
    LocalPenChoice.current?.let { SettingsTab(R.string.settings_tab_pen, "pen") { PenChoices() } },
    LocalLayoutChoice.current?.let { SettingsTab(R.string.settings_tab_view, "view") { LayoutChoices() } },
    LocalQuickChoice.current?.let { SettingsTab(R.string.reader_view_options, "quick") { QuickChoices(it) } },
    SettingsTab(R.string.settings_tab_about, "about") { About(beside) },
)

/** The look of the app, whether it has the whole screen, and how strongly what floats over a book shows. */
@Composable
private fun LookChoices() {
    ThemeRows()
    HorizontalDivider()
    FullScreenRow()
    BarStrengths()
}

/** The ways of the pen, each to take up or drop, with a line that says what it does. */
@Composable
private fun PenChoices() {
    PenHabit.entries.forEach { habit ->
        PenHabitRow(habit)
        Explained(HABITS_EXPLAINED.getValue(habit), from = EXPLAINED_FROM)
    }
}

/** How the book being read is laid out. It is that book's own: each book keeps its layout. */
@Composable
private fun LayoutChoices() {
    Explained(R.string.view_explained)
    QuickSettings(QuickSettings.LAYOUT).menu.forEachIndexed { position, kind ->
        if (position > 0) HorizontalDivider()
        kind.forEach { QuickRows(it) }
    }
}

/** What is in the menu of quick settings over a book: each setting to put in or take out. */
@Composable
private fun QuickChoices(choice: QuickChoice) {
    Explained(R.string.quick_explained)
    QuickItem.entries.forEach { item ->
        val within = item in choice.settings.chosen
        MenuChoice(QUICK_NAMED[item] ?: habitOf(item)?.label ?: R.string.reader_view_options, checked = within) {
            choice.onChoose(item, !within)
        }
    }
}

/** A line that says what the choices by it are for. */
@Composable
private fun Explained(words: Int, from: Int = EXPLAINED_EDGE) {
    Text(
        stringResource(words),
        Modifier.padding(start = from.dp, end = EXPLAINED_EDGE.dp, top = 2.dp, bottom = 10.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Which version this is, and the licences of what the app is built with, read where the sample book stands. */
@Composable
private fun About(beside: Beside) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_version, version), style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider()
    MenuChoice(R.string.licenses_title, checked = beside.licences) { beside.licences = !beside.licences }
}

private val HABITS_EXPLAINED = mapOf(
    PenHabit.ONLY_THE_PEN_DRAWS to R.string.habit_pen_only,
    PenHabit.TOUCH_BEGINS to R.string.habit_touch_begins,
    PenHabit.KEPT_FOR_WRITING to R.string.habit_kept_for_writing,
    PenHabit.KEPT_FROM_GOING_BACK to R.string.habit_kept_from_back,
)

/** What a quick setting is called in the list of them; a way of the pen is called what the pen's tab calls it. */
private val QUICK_NAMED = mapOf(
    QuickItem.VIEW_MODE to R.string.quick_view_mode,
    QuickItem.COVER_ALONE to R.string.view_cover_alone,
    QuickItem.RIGHT_TO_LEFT to R.string.view_right_to_left,
    QuickItem.CROP_MARGINS to R.string.view_crop_margins,
    QuickItem.FIT to R.string.quick_fit,
    QuickItem.THEME to R.string.quick_theme,
    QuickItem.TURN_EFFECT to R.string.quick_turn,
    QuickItem.FULL_SCREEN to R.string.full_screen,
)

/** As far in as the names of the choices begin, past the room for the tick. */
private const val EXPLAINED_FROM = 52
private const val EXPLAINED_EDGE = 16
