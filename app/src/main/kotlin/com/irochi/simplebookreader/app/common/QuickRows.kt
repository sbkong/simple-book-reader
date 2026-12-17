package com.irochi.simplebookreader.app.common

import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect

/**
 * The looks to choose from, the one in effect ticked: the same rows in the settings and in the
 * menu of quick settings. [onPicked] is told once one is chosen. Nothing where no choice is offered.
 */
@Composable
fun ThemeRows(onPicked: () -> Unit = {}) {
    val choice = LocalThemeChoice.current ?: return
    THEMES.forEach { (theme, label) ->
        val mine = choice.theme == theme
        MenuChoice(label, Chosen(mine, changed = mine && theme != ReaderTheme.SYSTEM)) {
            choice.onChoose(theme)
            onPicked()
        }
    }
}

/** The ways pages are turned, for every book, the one in effect ticked. */
@Composable
fun TurnRows(onPicked: () -> Unit = {}) {
    val choice = LocalTurnChoice.current ?: return
    TURNS.forEach { (effect, label) ->
        val mine = choice.effect == effect
        MenuChoice(label, Chosen(mine, changed = mine && effect != TurnEffect.DEFAULT)) {
            choice.onChoose(effect)
            onPicked()
        }
    }
}

/** Whether the app has the whole screen. */
@Composable
fun FullScreenRow(onPicked: () -> Unit = {}) {
    val screen = LocalFullScreenChoice.current ?: return
    MenuChoice(R.string.full_screen, Chosen(screen.on, changed = screen.on)) {
        screen.onChoose(!screen.on)
        onPicked()
    }
}

/** One way of the pen, to take up or drop. */
@Composable
fun PenHabitRow(habit: PenHabit, onPicked: () -> Unit = {}) {
    val choice = LocalPenChoice.current ?: return
    val taken = habit in choice.chosen
    MenuChoice(habit.label, Chosen(taken, changed = taken != (habit in choice.comes))) {
        choice.onChoose(habit, habit !in choice.chosen)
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
