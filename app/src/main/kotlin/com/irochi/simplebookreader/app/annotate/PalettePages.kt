package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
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
 * row turns the page. The first page holds the colours picked last, and its dot is a clock; every
 * other page ends with the button for any colour at all.
 */
@Composable
internal fun PalettePages(palette: Palette, onPick: (InkColor) -> Unit) {
    val turned = rememberPagerState(initialPage = 1) { palette.pages.size + 1 }
    val scope = rememberCoroutineScope()
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag(AnnotateTags.PALETTE)) {
        HorizontalPager(turned, Modifier.fillMaxWidth()) { page ->
            Row(
                Modifier.fillMaxWidth().height(PANEL_ROW.dp).padding(horizontal = DOTS_EDGE.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) { PaletteDots(palette, page, onPick) }
        }
        PageDots(0 until turned.pageCount, turned.currentPage) { page -> scope.launch { turned.scrollToPage(page) } }
    }
}

/**
 * The colours of one page of [palette], to be laid in a row or one under another. Page 0 is the
 * colours picked last.
 */
@Composable
internal fun PaletteDots(palette: Palette, page: Int, onPick: (InkColor) -> Unit) {
    val colors = palette.on(page)
    colors.forEach { color -> ColorDot(color, palette.has(color)) { onPick(color) } }
    if (colors.isEmpty()) Text(stringResource(R.string.palette_no_recent), color = panelLook().ink)
    if (page > 0) AnyColorDot(palette.chosen?.takeIf { now -> colors.none { it.hex() == now.hex() } }, palette.onOther)
}

/** The pages whose dots a narrow place has room for: the page [shown] and one on each side of it, of [pages] in all. */
internal fun dotsAround(shown: Int, pages: Int): IntRange {
    val first = (shown - 1).coerceIn(0, (pages - NARROW).coerceAtLeast(0))
    return first..(first + NARROW - 1).coerceAtMost(pages - 1)
}

/** The dots that say which page is shown and turn to another; the dot of the first page is a small clock. */
@Composable
internal fun PageDots(pages: IntRange, shown: Int, onTurn: (Int) -> Unit) {
    val look = panelLook()
    Row(
        Modifier.padding(top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(PAGE_GAP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pages.forEach { page ->
            val ink = if (shown == page) look.off else look.faint
            Box(
                Modifier.size(PAGE_TOUCH.dp).clip(CircleShape).clickable { onTurn(page) }
                    .testTag(AnnotateTags.palettePage(page)),
                contentAlignment = Alignment.Center,
            ) {
                if (page == 0) {
                    ToolGlyph(Glyph.CLOCK, tint = ink, modifier = Modifier.size(CLOCK.dp))
                } else {
                    Canvas(Modifier.size(PAGE_DOT.dp)) { drawCircle(ink) }
                }
            }
        }
    }
}

/** A colour to choose: a round spot of it, with a tick on it when it is the one chosen. */
@Composable
internal fun ColorDot(color: InkColor, chosen: Boolean, onPick: () -> Unit) {
    val name = stringResource(R.string.color_named, color.hex())
    val solid = Color(color.argb).copy(alpha = 1f)
    Box(
        modifier = Modifier
            .size(COLOR_DOT.dp)
            .clip(CircleShape)
            .clickable(onClick = onPick)
            .testTag(AnnotateTags.color(color.hex()))
            .semantics {
                contentDescription = name
                selected = chosen
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(solid)
            if (solid.luminance() > PALE) drawCircle(RIM, style = Stroke(1.dp.toPx()))
        }
        if (chosen) ToolGlyph(Glyph.CHECK, tint = tickOn(solid), modifier = Modifier.size(TICK.dp))
    }
}

/** A tick that shows on [color]: white, or dark on a colour too light for white. */
internal fun tickOn(color: Color): Color = if (color.luminance() > LIGHT) Color(DARK_TICK) else Color.White

/**
 * The many-coloured button that opens the picker for any colour at all. When the colour in use is
 * [apart] from those beside it, the button is a many-coloured ring around that colour.
 */
@Composable
private fun AnyColorDot(apart: InkColor?, onOpen: () -> Unit) {
    val name = stringResource(R.string.color_other)
    val panel = panelLook().panel
    Canvas(
        Modifier
            .size(COLOR_DOT.dp)
            .clip(CircleShape)
            .clickable(onClick = onOpen)
            .testTag(AnnotateTags.ANY_COLOR)
            .semantics { contentDescription = name },
    ) {
        drawCircle(Brush.sweepGradient(RAINBOW))
        if (apart == null) {
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = size.minDimension / 2))
        } else {
            drawCircle(panel, size.minDimension / 2 - RING.dp.toPx())
            drawCircle(Color(apart.argb).copy(alpha = 1f), size.minDimension / 2 - 2 * RING.dp.toPx())
        }
    }
}

private val RAINBOW = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
private const val RIM_ARGB = 0x33000000
private val RIM = Color(RIM_ARGB)
private const val DARK_TICK = 0xFF252525
internal const val COLOR_DOT = 24
private const val DOTS_EDGE = 20
private const val TICK = 16
private const val PALE = 0.85f
private const val LIGHT = 0.7f
private const val RING = 2
private const val NARROW = 3
private const val PAGE_TOUCH = 16
private const val PAGE_GAP = 3
private const val PAGE_DOT = 7
private const val CLOCK = 11
