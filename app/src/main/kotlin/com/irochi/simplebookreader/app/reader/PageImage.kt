package com.irochi.simplebookreader.app.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.fitInside
import com.irochi.simplebookreader.domain.reading.sharpBox

private sealed interface DrawnPage {
    data object Drawing : DrawnPage

    data object Failed : DrawnPage

    data class Done(val bitmap: Bitmap) : DrawnPage
}

/** What to draw: which page, with or without margins, and how enlarged it currently appears. */
data class PageRequest(
    val page: PageIndex,
    val cropMargins: Boolean,
    val zoomScale: Float,
    /** A found match on this page to mark, if any. */
    val highlight: TextRange? = null,
    /** Goes up when the book's file changes, so the page is drawn again with what was saved into it. */
    val fileRevision: Int = 0,
)

/**
 * Shows one page as large as fits in [box]. The page keeps that size on screen whatever
 * [PageRequest.zoomScale] is; a higher scale only makes the picture finer so it stays sharp when enlarged.
 */
@Composable
fun PageImage(pages: PageSource, request: PageRequest, box: PixelSize, modifier: Modifier = Modifier) =
    PageImage(pages, request, PageRoom(box), modifier)

/** The room a page is given: the [box] it must fit in, and the room it takes while it is still being drawn. */
class PageRoom(val box: PixelSize, val whileDrawing: Modifier = Modifier)

@Composable
fun PageImage(pages: PageSource, request: PageRequest, room: PageRoom, modifier: Modifier = Modifier) {
    val box = room.box
    val drawn by produceState<DrawnPage>(DrawnPage.Drawing, pages, request, box) {
        // The previous picture stays up while the next one is drawn, so the page never blinks.
        val fine = sharpBox(box, request.zoomScale, MAX_PIXELS)
        value = pages.render(request.page, fine, request.cropMargins, request.highlight)
            ?.let { DrawnPage.Done(it) } ?: DrawnPage.Failed
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (val current = drawn) {
            DrawnPage.Drawing -> Spacer(room.whileDrawing)
            DrawnPage.Failed -> Text(stringResource(R.string.reader_cannot_draw))
            is DrawnPage.Done -> {
                val shown = fitInside(current.bitmap.width.toFloat(), current.bitmap.height.toFloat(), box)
                val size = with(LocalDensity.current) { Modifier.size(shown.width.toDp(), shown.height.toDp()) }
                Image(current.bitmap.asImageBitmap(), contentDescription = null, size, contentScale = ContentScale.Fit)
            }
        }
    }
}

/** About 48 MB per page picture at four bytes a pixel. */
private const val MAX_PIXELS = 12_000_000
