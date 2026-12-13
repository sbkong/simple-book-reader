package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.FLOATING_BAR
import com.irochi.simplebookreader.app.common.FloatingHandle
import com.irochi.simplebookreader.app.common.FloatingLine
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.aboveSystemGestures
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import kotlin.math.roundToInt

/**
 * A bar floating along the bottom for moving quickly through a long book. The book follows the handle
 * while it is dragged, page by page, and [onHeld] is told while a finger has it. When no finger
 * does, the handle stands at the page being read.
 */
@Composable
fun PageSlider(page: PageIndex, pageCount: PageCount, onHeld: (Boolean) -> Unit = {}, onGoTo: (PageIndex) -> Unit) {
    val last = pageCount.value - 1
    if (last < 1) return
    val handle = remember(last) { SliderState(page.value.toFloat(), NO_STEPS, 0f..last.toFloat()) }
    val held = remember { mutableStateOf(false) }
    val tell by rememberUpdatedState(Told(onHeld, onGoTo))
    LaunchedEffect(page, held.value) { if (!held.value) handle.value = page.value.toFloat() }
    val label = stringResource(R.string.reader_page_slider)
    // The same two answers for as long as the handle lasts: new ones would end a drag under way.
    val onChange = remember(handle) {
        { to: Float ->
            handle.value = to
            held.value = true
            tell.held(true)
            tell.goTo(PageIndex(to.roundToInt().coerceIn(0, last)))
        }
    }
    val onFinished = remember(handle) {
        {
            held.value = false
            tell.held(false)
        }
    }
    Slider(
        state = handle,
        onValueChange = onChange,
        onValueChangeFinished = onFinished,
        modifier = Modifier
            .fillMaxWidth()
            .aboveSystemGestures()
            .height(FLOATING_BAR)
            .padding(horizontal = 16.dp)
            .semantics { contentDescription = label }
            .testTag(ReaderTags.PAGE_SLIDER),
        thumb = { FloatingHandle() },
        track = { FloatingLine() },
    )
}

/** Whom the bar tells that a finger has it or has let go, and which page it was dragged to. */
private class Told(val held: (Boolean) -> Unit, val goTo: (PageIndex) -> Unit)

/**
 * Shows [pages] without the effect pages are turned with for as long as the bar is [held]: a
 * book dragged through is at each page at once, also where that page is the next one.
 */
@Composable
internal fun PagesLeaptThrough(held: Boolean, pages: @Composable () -> Unit) {
    val turn = LocalTurnChoice.current
    CompositionLocalProvider(LocalTurnChoice provides turn.takeUnless { held }, content = pages)
}

/** The handle moves smoothly; the page it stands for is the nearest one. */
private const val NO_STEPS = 0
