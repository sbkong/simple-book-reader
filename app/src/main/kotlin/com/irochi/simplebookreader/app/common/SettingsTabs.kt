package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect

/**
 * The tabs of the settings, each with its sample: how the app looks, how pages are turned, the
 * ways of the pen, and about the app. A tab is there only where its choice is offered.
 */
@Composable
internal fun settingsTabs(): List<SettingsTab> {
    val turn = LocalTurnChoice.current
    val pen = LocalPenChoice.current
    // How many times an effect has been chosen: the sample turns each time, even for the one in effect.
    var asked by remember { mutableIntStateOf(0) }
    return listOfNotNull(
        SettingsTab(R.string.settings_tab_look, "look", { LookChoices() }) { LookSample() },
        turn?.let { now ->
            val choices = TurnChoice(now.effect) {
                asked++
                now.onChoose(it)
            }
            SettingsTab(R.string.settings_tab_turn, "turn", { TurnChoices(choices) }) { TurnSample(now.effect, asked) }
        },
        pen?.let { SettingsTab(R.string.settings_tab_pen, "pen", { PenChoices(it) }) { HabitSample(it.chosen) } },
        SettingsTab(R.string.settings_tab_about, "about", { About() }) { LookSample() },
    )
}

/** The look of the app, whether it has the whole screen, and how strongly what floats over a book shows. */
@Composable
private fun LookChoices() {
    val choice = LocalThemeChoice.current
    THEMES.forEach { (theme, label) ->
        MenuChoice(label, checked = choice?.theme == theme) { choice?.onChoose?.invoke(theme) }
    }
    LocalFullScreenChoice.current?.let { screen ->
        HorizontalDivider()
        MenuChoice(R.string.full_screen, checked = screen.on) { screen.onChoose(!screen.on) }
    }
    BarStrengths()
}

/** How pages are turned, for every book. */
@Composable
private fun TurnChoices(choice: TurnChoice) {
    TURNS.forEach { (effect, label) ->
        MenuChoice(label, checked = choice.effect == effect) { choice.onChoose(effect) }
    }
}

/** The ways of the pen, each to take up or drop, with a line that says what it does. */
@Composable
private fun PenChoices(choice: PenChoice) {
    PenHabit.entries.forEach { habit ->
        MenuChoice(habit.label, checked = habit in choice.chosen) { choice.onChoose(habit, habit !in choice.chosen) }
        Text(
            stringResource(HABITS_EXPLAINED.getValue(habit)),
            Modifier.padding(start = EXPLAINED_FROM.dp, end = 16.dp, bottom = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Which version this is, and the licences of what the app is built with. */
@Composable
private fun About() {
    var licenses by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_version, version), style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider()
    MenuChoice(R.string.licenses_title) { licenses = true }
    if (licenses) LicensesDialog { licenses = false }
}

private val TURNS = listOf(
    TurnEffect.FLIP to R.string.turn_flip,
    TurnEffect.SLIDE to R.string.turn_slide,
    TurnEffect.FADE to R.string.turn_fade,
    TurnEffect.NONE to R.string.turn_none,
)

private val THEMES = listOf(
    ReaderTheme.SYSTEM to R.string.theme_system,
    ReaderTheme.LIGHT to R.string.theme_light,
    ReaderTheme.DARK to R.string.theme_dark,
    ReaderTheme.SEPIA to R.string.theme_sepia,
)

private val HABITS_EXPLAINED = mapOf(
    PenHabit.ONLY_THE_PEN_DRAWS to R.string.habit_pen_only,
    PenHabit.TOUCH_BEGINS to R.string.habit_touch_begins,
    PenHabit.KEPT_FOR_WRITING to R.string.habit_kept_for_writing,
    PenHabit.KEPT_FROM_GOING_BACK to R.string.habit_kept_from_back,
)

/** As far in as the names of the choices begin, past the room for the tick. */
private const val EXPLAINED_FROM = 52
