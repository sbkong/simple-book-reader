package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.PenChoice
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
        PenChoice(!now.penTurns) { keep -> scope.launch { pens.save(now.keptForWriting(keep)) } }
    }
    CompositionLocalProvider(LocalPenChoice provides choice, content = content)
}

/** The pens with the pen kept for writing, or left to turn pages. */
internal fun Pens.keptForWriting(kept: Boolean): Pens = copy(penTurns = !kept)
