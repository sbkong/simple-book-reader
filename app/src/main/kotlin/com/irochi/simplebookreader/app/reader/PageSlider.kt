package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.aboveSystemGestures
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import kotlin.math.roundToInt

/**
 * A bar along the bottom for moving quickly through a long book. Dragging only moves the handle;
 * the book goes to the page when the finger lets go, so pages in between are not drawn.
 */
@Composable
fun PageSlider(page: PageIndex, pageCount: PageCount, onGoTo: (PageIndex) -> Unit) {
    val last = pageCount.value - 1
    if (last < 1) return
    val handle = remember(page, last) { SliderState(page.value.toFloat(), NO_STEPS, 0f..last.toFloat()) }
    val label = stringResource(R.string.reader_page_slider)
    Slider(
        state = handle,
        onValueChange = { handle.value = it },
        onValueChangeFinished = { onGoTo(PageIndex(handle.value.roundToInt().coerceIn(0, last))) },
        modifier = Modifier
            .fillMaxWidth()
            .aboveSystemGestures()
            .height(HEIGHT.dp)
            .padding(horizontal = 16.dp)
            .semantics { contentDescription = label }
            .testTag(ReaderTags.PAGE_SLIDER),
    )
}

private const val HEIGHT = 36

/** The handle moves smoothly; the page it lands on is worked out when the finger lets go. */
private const val NO_STEPS = 0
