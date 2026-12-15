package com.irochi.simplebookreader.app.annotate

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.annotation.Pens

/**
 * Where a pen is held just over the page with the eraser or the selection tool in hand, the
 * device shows that tool's picture in place of its own pointer, as Samsung Notes does: the eraser,
 * or the loop or the frame the selection tool is set to. With any other tool nothing is changed.
 */
@Composable
internal fun Modifier.toolPointer(tool: Tool, pens: Pens): Modifier {
    if (tool != Tool.ERASER && tool != Tool.SELECT) return this
    val glyph = glyphOf(tool, pens)
    val density = LocalDensity.current
    val pointer = remember(glyph, density) { pointerOf(glyph, density) }
    return pointerHoverIcon(pointer, overrideDescendants = true)
}

/** A pointer that is [glyph], with its middle where the pen points. */
private fun pointerOf(glyph: Glyph, density: Density): PointerIcon {
    val picture = pointerPicture(glyph, density)
    val middle = picture.width / 2f
    return PointerIcon(android.view.PointerIcon.create(picture.asAndroidBitmap(), middle, middle))
}

/** [glyph] drawn small in grey on nothing, as it is shown under a pen held over the page. */
internal fun pointerPicture(glyph: Glyph, density: Density): ImageBitmap {
    val side = with(density) { POINTER.dp.roundToPx() }
    val picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(side.toFloat(), side.toFloat())) {
        drawGlyph(glyph, GlyphColors(GREY, GREY))
    }
    return picture
}

/** As large as the pointer Samsung Notes shows, on a tablet. */
private const val POINTER = 22
private const val GREY_ARGB = 0xFF6B6B6B
private val GREY = Color(GREY_ARGB)
