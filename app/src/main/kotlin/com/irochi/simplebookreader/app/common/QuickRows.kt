package com.irochi.simplebookreader.app.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect

/**
 * The looks to choose from, the one in effect on a filled ground: the same rows in the settings
 * and in the menu of quick settings. [onPicked] is told once one is chosen. Nothing where no
 * choice is offered.
 */
@Composable
fun ThemeRows(onPicked: () -> Unit = {}) {
    val choice = LocalThemeChoice.current ?: return
    THEMES.forEach { (theme, label) ->
        ChoiceRow(stringResource(label), chosen = choice.theme == theme) {
            choice.onChoose(theme)
            onPicked()
        }
    }
}

/** The ways pages are turned, for every book, the one in effect on a filled ground. */
@Composable
fun TurnRows(onPicked: () -> Unit = {}) {
    val choice = LocalTurnChoice.current ?: return
    TURNS.forEach { (effect, label) ->
        ChoiceRow(stringResource(label), chosen = choice.effect == effect) {
            choice.onChoose(effect)
            onPicked()
        }
    }
}

/** Whether the app has the whole screen. */
@Composable
fun FullScreenRow(onPicked: () -> Unit = {}) {
    val screen = LocalFullScreenChoice.current ?: return
    SwitchRow(stringResource(R.string.full_screen), screen.on) {
        screen.onChoose(it)
        onPicked()
    }
}

/** Whether the row of open books is over an open book. */
@Composable
fun OpenBooksSwitch(onPicked: () -> Unit = {}) {
    val row = LocalOpenBooksChoice.current ?: return
    SwitchRow(stringResource(R.string.open_books_row), row.shown) {
        row.onChoose(it)
        onPicked()
    }
}

/** One way of the pen, to take up or drop. */
@Composable
fun PenHabitRow(habit: PenHabit, onPicked: () -> Unit = {}) {
    val choice = LocalPenChoice.current ?: return
    SwitchRow(stringResource(habit.label), on = habit in choice.chosen) {
        choice.onChoose(habit, it)
        onPicked()
    }
}

/** The way of the pen a quick setting stands for; null for a setting that is about something else. */
fun habitOf(item: QuickItem): PenHabit? = HABITS[item]

private val HABITS = mapOf(
    QuickItem.PEN_ONLY to PenHabit.ONLY_THE_PEN_DRAWS,
    QuickItem.PEN_BEGINS to PenHabit.TOUCH_BEGINS,
    QuickItem.PEN_KEPT_FOR_WRITING to PenHabit.KEPT_FOR_WRITING,
    QuickItem.PEN_KEPT_FROM_GOING_BACK to PenHabit.KEPT_FROM_GOING_BACK,
)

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
