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
import com.irochi.simplebookreader.app.common.Chosen
import com.irochi.simplebookreader.app.common.FullScreenRow
import com.irochi.simplebookreader.app.common.LocalBoxSideChoice
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.LocalPlacesChoice
import com.irochi.simplebookreader.app.common.LocalQuickChoice
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.app.common.OnShow
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.PenHabitRow
import com.irochi.simplebookreader.app.common.QuickChoice
import com.irochi.simplebookreader.app.common.ThemeRows
import com.irochi.simplebookreader.app.common.TurnRows
import com.irochi.simplebookreader.app.common.habitOf
import com.irochi.simplebookreader.app.reader.LayoutChoice
import com.irochi.simplebookreader.app.reader.LocalBookBeingRead
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.app.reader.QuickRows
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.QuickSettings

/**
 * The tabs of the settings: how the app looks, how pages are turned, the ways of the pen, how a
 * book is laid out, what is in the menu of quick settings, where the panels stand, and about the
 * app. A tab is there only where its choice is offered. What is chosen holds for every book,
 * but the layout of a book the settings were opened from: that is the book's own, and can be had
 * as books come again.
 */
@Composable
internal fun settingsTabs(beside: Beside): List<SettingsTab> {
    val placing = Placing(LocalBoxSideChoice.current, LocalPlacesChoice.current)
    return listOfNotNull(
        SettingsTab(R.string.settings_tab_look, "look") { LookChoices() },
        LocalTurnChoice.current?.let {
            // The book shown turns a page each time an effect is chosen, the one in effect too.
            SettingsTab(R.string.settings_tab_turn, "turn") { TurnRows { beside.turns++ } }
        },
        LocalPenChoice.current?.let { SettingsTab(R.string.settings_tab_pen, "pen") { PenChoices() } },
        LocalLayoutChoice.current?.let { layout ->
            val comes = asItComes(layout, ofABook = LocalBookBeingRead.current != null)
            SettingsTab(R.string.settings_tab_view, "view", comes) { LayoutChoices() }
        },
        LocalQuickChoice.current?.let { quick ->
            SettingsTab(R.string.reader_view_options, "quick") { QuickChoices(quick) }
        },
        placing.takeIf { it.any }?.let {
            // What is placed is brought out on the book, to be seen where it goes.
            val shown = OnShow(list = true, toolBox = true)
            SettingsTab(R.string.settings_tab_places, "places", onShow = shown) { PlaceChoices(it) }
        },
        SettingsTab(R.string.settings_tab_about, "about") { About(beside) },
    )
}

/**
 * A book's own layout taken back to the one for all books. The layout for all books, chosen
 * where no book is read, is what books come with: it has nothing to go back to.
 */
private fun asItComes(layout: LayoutChoice, ofABook: Boolean): AsItComes? =
    if (ofABook) AsItComes(layout.changed) { layout.choices.lookLike(layout.comes) } else null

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

/**
 * How a book is laid out: the book being read, whose own it is, where the settings were opened
 * from one; and otherwise every book that has no layout of its own.
 */
@Composable
private fun LayoutChoices() {
    Explained(if (LocalBookBeingRead.current != null) R.string.view_for_book else R.string.view_for_default)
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
        val name = QUICK_NAMED[item] ?: habitOf(item)?.label ?: R.string.reader_view_options
        MenuChoice(name, Chosen(within, changed = within != (item in QuickSettings.LAYOUT))) {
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
