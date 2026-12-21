package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp

/**
 * A menu that opens over the screen, with the shadow everything that floats throws: the same on
 * either side wherever the menu opens. The menu the toolkit draws throws the system's shadow,
 * which leans to the right when the menu opens by the right edge. So the toolkit's menu is left
 * with nothing to show, and the menu's plate is drawn inside it with room around for its shadow.
 */
@Composable
fun FloatMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        val plate = Modifier.padding(horizontal = SHADOW_ROOM.dp).floatShadow(MenuDefaults.shape, Lift.WINDOW)
        Surface(plate, MenuDefaults.shape, MenuDefaults.containerColor, tonalElevation = MenuDefaults.TonalElevation) {
            Column(Modifier.padding(vertical = ROWS_EDGE.dp), content = content)
        }
    }
}

/** The room beside the plate that its shadow is drawn in; above and below, the toolkit's menu leaves as much. */
private const val SHADOW_ROOM = 10

/** Between the plate's edge and its first and last row, as the toolkit's menu has it. */
private const val ROWS_EDGE = 8
