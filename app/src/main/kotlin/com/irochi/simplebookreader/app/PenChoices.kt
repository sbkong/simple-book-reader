package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.PenChoice
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.settings.LocalPenSettings
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import kotlinx.coroutines.launch

/**
 * Lets everything in [content] show and change what the pen is kept for, as the app's settings
 * do. The choice is one of the pens' settings, kept with them, and offered once those are read.
 */
@Composable
internal fun WithPenChoice(pens: PenSettings, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val kept by remember(pens) { pens.pens() }.collectAsState(initial = null)
    val choice = kept?.let { now ->
        PenChoice(now.habits()) { habit, taken -> scope.launch { pens.save(now.with(habit, taken)) } }
    }
    CompositionLocalProvider(LocalPenChoice provides choice, LocalPenSettings provides pens, content = content)
}

/** The ways of the pen that are chosen in these settings. */
internal fun Pens.habits(): Set<PenHabit> = PenHabit.entries.filter { has(it) }.toSet()

private fun Pens.has(habit: PenHabit): Boolean = when (habit) {
    PenHabit.ONLY_THE_PEN_DRAWS -> penOnly
    PenHabit.TOUCH_BEGINS -> penStarts
    PenHabit.KEPT_FOR_WRITING -> !penTurns
    PenHabit.KEPT_FROM_GOING_BACK -> !penGoesBack
}

/** The pens with [habit] taken up, or dropped. */
internal fun Pens.with(habit: PenHabit, taken: Boolean): Pens = when (habit) {
    PenHabit.ONLY_THE_PEN_DRAWS -> copy(penOnly = taken)
    PenHabit.TOUCH_BEGINS -> copy(penStarts = taken)
    PenHabit.KEPT_FOR_WRITING -> copy(penTurns = !taken)
    PenHabit.KEPT_FROM_GOING_BACK -> copy(penGoesBack = !taken)
}
