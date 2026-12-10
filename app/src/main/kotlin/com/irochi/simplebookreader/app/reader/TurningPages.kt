package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import com.irochi.simplebookreader.app.common.sheet
import com.irochi.simplebookreader.domain.PageIndex

/**
 * Shows the views of [scene] one on another: the one being read, and during a turn the one
 * arriving, each page looking as the turn has it at that moment. A view that is not part of the
 * turn is kept ready but takes no room and is not on screen. [page] draws one page; it is told
 * whether the page belongs to the view being read.
 */
@Composable
internal fun PagesInTurn(scene: TurnScene, screenWidth: Int, page: @Composable (PageIndex, TurnView) -> Unit) {
    Layout(
        content = {
            scene.views.forEach { view ->
                key(view.anchor) {
                    Row {
                        view.pages.forEachIndexed { index, shown ->
                            Box(Modifier.sheet(screenWidth) { scene.sheetOf(view, index) }) { page(shown, view) }
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val measured = measurables.map { it.measure(constraints) }
        val room = measured[scene.views.indexOf(scene.base)]
        layout(room.width, room.height) {
            scene.views.forEachIndexed { index, view ->
                val depth = scene.depthOf(view) ?: return@forEachIndexed
                val picture = measured[index]
                picture.place((room.width - picture.width) / 2, (room.height - picture.height) / 2, depth)
            }
        }
    }
}
