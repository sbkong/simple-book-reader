package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R

/**
 * Whether the side panel of an open book is pinned. Unpinned it comes in over the book and goes
 * when a place is chosen in it or the book is touched. Pinned it stands beside the book and
 * stays, so the reader can go from place to place with it in sight; put away, it stays pinned and
 * comes back beside the book. Only its pin unpins it.
 */
@Stable
internal class SidePanel {
    var pinned by mutableStateOf(false)
        private set
    private var away by mutableStateOf(false)

    /** Whether the pinned panel stands beside the book now. */
    val beside: Boolean get() = pinned && !away

    /** Pins the panel beside the book; [shutTheOther] puts away the one that lay over the book. */
    fun pin(shutTheOther: () -> Unit) {
        pinned = true
        away = false
        shutTheOther()
    }

    fun unpin() {
        pinned = false
        away = false
    }

    /** Puts the pinned panel away; it stays pinned. */
    fun shut() {
        away = true
    }

    /** The button for the panel was touched: a pinned panel goes or comes back, else it does [open]. */
    fun asked(open: () -> Unit) {
        if (pinned) away = !away else open()
    }
}

/** Whether the panel is pinned, and what its pin (pin or unpin) and its cross (put away) do. */
internal data class Pinning(val pinned: Boolean, val onPin: () -> Unit, val onClose: () -> Unit)

/** The panel under a row with its pin and its cross. */
@Composable
internal fun PanelWithPin(pinning: Pinning, panel: @Composable () -> Unit) {
    val row = Modifier.fillMaxWidth().height(PIN_ROW.dp).padding(horizontal = 4.dp)
    Row(row, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f))
        val says = if (pinning.pinned) R.string.panel_unpin else R.string.panel_pin
        IconButton(pinning.onPin, Modifier.testTag(BookTags.PANEL_PIN)) {
            val tint = if (pinning.pinned) MaterialTheme.colorScheme.primary else LocalContentColor.current
            Icon(LineIcons.Pin, stringResource(says), tint = tint)
        }
        IconButton(pinning.onClose, Modifier.testTag(BookTags.PANEL_CLOSE)) {
            Icon(LineIcons.Close, stringResource(R.string.panel_close))
        }
    }
    panel()
}

/** The panel standing beside the book, as wide as it is when it lies over the book. */
@Composable
internal fun PinnedPanel(pinning: Pinning, panel: @Composable () -> Unit) {
    val room = Modifier.width(PINNED_WIDE.dp).fillMaxHeight().padding(top = LocalFloatTop.current)
    Surface(room.testTag(BookTags.PANEL_PINNED), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column { PanelWithPin(pinning, panel) }
    }
}

private const val PINNED_WIDE = 360
private const val PIN_ROW = 44
