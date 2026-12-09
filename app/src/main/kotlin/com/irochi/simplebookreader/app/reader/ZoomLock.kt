package com.irochi.simplebookreader.app.reader

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
            imageVector = if (locked) Icons.Filled.Lock else LockOpen,
            contentDescription = says,
            tint = if (locked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}

/** An open padlock. The small set of icons the app ships has only the closed one. */
private val LockOpen: ImageVector by lazy {
    ImageVector.Builder("LockOpen", SIZE.dp, SIZE.dp, SIZE, SIZE)
        .addPath(PathParser().parsePathString(OPEN).toNodes(), fill = SolidColor(Color.Black))
        .build()
}

private const val SIZE = 24f
private const val OPEN = "M12,17c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2z" +
    "M18,8h-1L17,6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6h1.9c0,-1.71 1.39,-3.1 3.1,-3.1" +
    " 1.71,0 3.1,1.39 3.1,3.1v2L6,8c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2L20,10" +
    "c0,-1.1 -0.9,-2 -2,-2zM18,20L6,20L6,10h12v10z"
