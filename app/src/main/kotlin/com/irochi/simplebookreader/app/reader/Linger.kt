package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * How long what floats along the bottom stays after a turn of the page, in milliseconds, when it
 * shows only because the page was turned. After one turn it soon goes. A turn made while it is
 * still there is one of several in a row, and after those it stays longer: the reader is leafing
 * through and looking at where they are.
 */
internal fun lingerMillis(turnsInARow: Int): Long = if (turnsInARow <= 1) AFTER_ONE_TURN else AFTER_SEVERAL

/**
 * Whether the reader has just come to [place] from another, so that what says where they are
 * shows for a moment even while the bars are put away. The place the book opens at is not come to.
 */
@Composable
internal fun <P> justCameTo(place: P): Boolean {
    var from by remember { mutableStateOf(place) }
    var turns by remember { mutableIntStateOf(0) }
    LaunchedEffect(place) {
        if (place != from) {
            from = place
            turns += 1
            delay(lingerMillis(turns))
            turns = 0
        }
    }
    return turns > 0
}

private const val AFTER_ONE_TURN = 1_500L
private const val AFTER_SEVERAL = 2_700L
