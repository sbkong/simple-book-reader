package com.irochi.simplebookreader.app.reader

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode

/**
 * The padlock in the top bar. Closing it keeps the page enlarged and placed as it is just now,
 * for every page of this book and the next time the book is opened; opening it lets the fingers
 * move the page again. A column of pages scrolled up and down is never enlarged, so it has none.
 */
@Composable
fun ZoomLockButton(layout: ReadingLayout, seen: ZoomSeen, choices: ViewChoices) {
    if (layout.mode == ViewMode.Continuous) return
    val locked = layout.lockedZoom != null
    val says = stringResource(if (locked) R.string.zoom_unlock else R.string.zoom_lock)
    IconButton(
        onClick = { choices.lock(if (locked) null else seen.zoom) },
        modifier = Modifier.testTag(ReaderTags.ZOOM_LOCK),
    ) {
        Icon(
            imageVector = if (locked) LineIcons.Lock else LineIcons.LockOpen,
            contentDescription = says,
            tint = if (locked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}
