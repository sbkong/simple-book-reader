package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The ground every row lies on that is touched, in [colour] where it is filled in: as far in
 * from the sides of its panel and as round as any other. It is put before what makes the row
 * touched, so that the mark of a touch spreads over the same ground on every row, never further.
 */
fun Modifier.rowGround(colour: Color = Color.Transparent): Modifier =
    padding(horizontal = Tokens.GROUND_EDGE.dp).clip(RoundedCornerShape(Tokens.ROW_ROUND.dp)).background(colour)

/** The room what is on a row has within its ground: as tall as any row, and written from the same edge. */
fun Modifier.rowWithin(): Modifier =
    heightIn(min = Tokens.ROW.dp).padding(horizontal = (Tokens.EDGE - Tokens.GROUND_EDGE).dp)

/**
 * A row of a list that is gone to by touching it: on the ground every row has, the mark of a
 * touch spreading over that and no further, and written from the edge every row is written from.
 */
fun Modifier.listRow(onPick: () -> Unit): Modifier {
    val within = (Tokens.EDGE - Tokens.GROUND_EDGE).dp
    return fillMaxWidth().rowGround().clickable(onClick = onPick).padding(start = within, end = within / 2)
}

/**
 * The line that parts one group of rows from the next, keeping the same way from the row above
 * it and the row below it wherever it is drawn: a row filled in beside it never touches it.
 */
@Composable
fun RowsDivider() = HorizontalDivider(Modifier.padding(vertical = Tokens.LINE_GAP.dp))
