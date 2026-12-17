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
 * The side panel of an open book: whether it is out, and whether it is pinned. Unpinned it lies
 * over the book, and goes when a place is chosen in it or the book is touched. Pinned it stands
 * beside the book and stays, so the reader can go from place to place with it in sight. Pinning
 * and unpinning leave it out where it is: only the book makes room for it, or takes the room
 * back. Put away, it stays pinned, and comes back beside the book.
 */
@Stable
internal class SidePanel {
    var pinned by mutableStateOf(false)
        private set
    var out by mutableStateOf(false)
        private set

    /** How the panel stands now; where it is [onShow], it stands out beside the book whatever the reader left it as. */
    fun now(onShow: Boolean = false): PanelNow = PanelNow(pinned || onShow, out || onShow)

    /** The pin was touched: a panel lying over the book stands beside it from then on, and the other way about. */
    fun togglePin() {
        pinned = !pinned
    }

    /** Puts the panel away, as its cross does; a pinned one stays pinned. */
    fun shut() {
        out = false
    }

    /** The button for the panel was touched: it brings the panel out, and puts a pinned one that is out away. */
    fun asked() {
        out = !pinned || !out
    }

    /** A place was chosen in the panel, or the book touched beside it: a panel lying over the book goes. */
    fun passed() {
        if (!pinned) out = false
    }
}

/** How the panel stands at one moment. */
internal class PanelNow(val pinned: Boolean, val out: Boolean) {
    /** Out and pinned: beside the book, which has the rest of the room. */
    val beside: Boolean get() = pinned && out

    /** Out and not pinned: over the book, which is dimmed behind it. */
    val over: Boolean get() = out && !pinned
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

private const val PIN_ROW = 44
