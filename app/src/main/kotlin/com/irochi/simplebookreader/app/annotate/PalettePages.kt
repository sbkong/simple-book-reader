package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.hex
import kotlinx.coroutines.launch

/**
 * A row of colours to choose from, a page at a time: sliding sideways or touching a dot under the
 * row turns the page. The first page holds the colours picked last; every other page ends with
 * the button for any colour at all.
 */
@Composable
internal fun PalettePages(palette: Palette, onPick: (InkColor) -> Unit) {
    val turned = rememberPagerState(initialPage = 1) { palette.pages.size + 1 }
    val scope = rememberCoroutineScope()
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag(AnnotateTags.PALETTE)) {
        HorizontalPager(turned, Modifier.fillMaxWidth()) { page ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val colors = if (page == 0) palette.recent else palette.pages[page - 1]
                colors.forEach { color -> ColorDot(color, palette.chosen?.hex() == color.hex()) { onPick(color) } }
                if (colors.isEmpty()) {
                    Text(stringResource(R.string.palette_no_recent), Modifier.padding(vertical = 4.dp))
                }
                if (page > 0) AnyColorDot(palette.onOther)
            }
        }
        Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(turned.pageCount) { page ->
                val shown = turned.currentPage == page
                val dot = if (shown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant
                Box(
                    Modifier
                        .size(PAGE_DOT.dp)
                        .clip(CircleShape)
                        .background(dot)
                        .clickable { scope.launch { turned.scrollToPage(page) } }
                        .testTag(AnnotateTags.palettePage(page)),
                )
            }
        }
    }
}

@Composable
internal fun ColorDot(color: InkColor, chosen: Boolean, onPick: () -> Unit) {
    val ring = if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent
    val name = stringResource(R.string.color_named, color.hex())
    Box(
        modifier = Modifier
            .size(DOT.dp)
            .border(2.dp, ring, CircleShape)
            .padding(3.dp)
            .clip(CircleShape)
            .background(Color(color.argb).copy(alpha = 1f))
            .clickable(onClick = onPick)
            .testTag(AnnotateTags.color(color.hex()))
            .semantics {
                contentDescription = name
                selected = chosen
            },
    )
}

/** The many-coloured button that opens the picker for any colour at all. */
@Composable
private fun AnyColorDot(onOpen: () -> Unit) {
    val name = stringResource(R.string.color_other)
    Canvas(
        Modifier
            .size(DOT.dp)
            .padding(3.dp)
            .clip(CircleShape)
            .clickable(onClick = onOpen)
            .testTag(AnnotateTags.ANY_COLOR)
            .semantics { contentDescription = name },
    ) { drawCircle(Brush.sweepGradient(RAINBOW)) }
}

private val RAINBOW = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
private const val DOT = 32
private const val PAGE_DOT = 8
