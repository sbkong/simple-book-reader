package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.irochi.simplebookreader.app.common.BoxSideChoice
import com.irochi.simplebookreader.app.common.LocalBoxSideChoice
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
    val chosen = kept?.let { now -> ChosenOfPens(now) { changed -> scope.launch { pens.save(changed) } } }
    Offered(Offer(chosen, pens), content)
}

/** What the settings choose of the pens as they stand [now], each choice kept at once. */
private class ChosenOfPens(now: Pens, keep: (Pens) -> Unit) {
    val ways = PenChoice(now.habits(), AS_THEY_COME.habits(), { keep(now.asItComes()) }) { habit, taken ->
        keep(now.with(habit, taken))
    }
    val box = BoxSideChoice(now.more.side, AS_THEY_COME.more.side) { side ->
        keep(now.copy(more = now.more.copy(side = side)))
    }
}

/** The pens and their choices as the screens are offered them; no choice until the pens have been read. */
private class Offer(chosen: ChosenOfPens?, val pens: PenSettings) {
    val ways: PenChoice? = chosen?.ways
    val box: BoxSideChoice? = chosen?.box
}

@Composable
private fun Offered(offer: Offer, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalPenChoice provides offer.ways,
        LocalBoxSideChoice provides offer.box,
        LocalPenSettings provides offer.pens,
        content = content,
    )
}

/** The pens before the reader has set anything. */
private val AS_THEY_COME = Pens()

/** These pens with the ways of the pen as they come; whatever else was set stays. */
private fun Pens.asItComes(): Pens = PenHabit.entries.fold(this) { pens, habit ->
    pens.with(habit, habit in AS_THEY_COME.habits())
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
