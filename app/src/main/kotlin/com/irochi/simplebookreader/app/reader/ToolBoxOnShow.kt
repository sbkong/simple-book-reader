package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.irochi.simplebookreader.app.common.LocalOnShow

/**
 * Brings the tool box out while the settings would show it, as while its place is chosen, and
 * puts it away again afterwards unless the reader had it out already or took to annotating
 * meanwhile: [start] begins annotating, [finish] ends it, and [annotating] says whether it is on.
 */
@Composable
internal fun ToolBoxOnShow(annotating: Boolean, start: () -> Unit, finish: () -> Unit) {
    val wanted = LocalOnShow.current.toolBox
    var broughtOut by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(Triple(annotating, start, finish))
    LaunchedEffect(wanted) {
        val (on, begin, end) = now
        if (wanted && !on) {
            begin()
            broughtOut = true
        } else if (!wanted && broughtOut) {
            if (on) end()
            broughtOut = false
        }
    }
}
