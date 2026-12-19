package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Whether the parts of the app that have not yet been brought to the one look are shown as they
 * are proposed to be: the same rows, switches, way out and colours as the settings. While the
 * look is being decided both are kept, so that the whole app can be tried either way; once it is
 * decided only one of them stays.
 */
val LocalProposedLook = staticCompositionLocalOf { false }

/** Which of the two looks the app is shown in, and how the other is tried. */
class LookChoice(val proposed: Boolean, val onChoose: (Boolean) -> Unit)

/** Null where the look cannot be chosen: everywhere but in a build that is still being shaped. */
val LocalLookChoice = staticCompositionLocalOf<LookChoice?> { null }

/** How far in from the side of a list in a book's panel its rows begin: as every row does, as proposed. */
@Composable
fun listEdge(): Dp = if (LocalProposedLook.current) Tokens.EDGE.dp else LIST_EDGE.dp

/**
 * A row of a list in a book's panel that is gone to by touching it. As proposed it lies on the
 * ground every row has, and the mark of a touch spreads over that and no further; as it is, the
 * touch marks the row from side to side. [end] is how far its far end keeps from the panel's side.
 */
@Composable
fun Modifier.listRow(end: Dp = LIST_END.dp, onPick: () -> Unit): Modifier {
    val asItIs = fillMaxWidth().clickable(onClick = onPick).padding(start = LIST_EDGE.dp, end = end)
    if (!LocalProposedLook.current) return asItIs
    val within = (Tokens.EDGE - Tokens.GROUND_EDGE).dp
    return fillMaxWidth().rowGround().clickable(onClick = onPick).padding(start = within, end = minOf(end, within))
}

private const val LIST_EDGE = 28
private const val LIST_END = 12
