package com.simplebookreader.app.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import com.simplebookreader.app.R
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.reading.PixelSize

private sealed interface DrawnPage {
    data object Drawing : DrawnPage

    data object Failed : DrawnPage

    data class Done(val bitmap: Bitmap) : DrawnPage
}

/** Shows one page, scaled to fit the space it is given. */
@Composable
fun PageImage(
    pages: PageSource,
    page: PageIndex,
    cropMargins: Boolean,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = alignment) {
        val box = PixelSize(constraints.maxWidth, constraints.maxHeight)
        val drawn by produceState<DrawnPage>(DrawnPage.Drawing, pages, page, box, cropMargins) {
            value = pages.render(page, box, cropMargins)?.let { DrawnPage.Done(it) } ?: DrawnPage.Failed
        }
        when (val current = drawn) {
            DrawnPage.Drawing -> Unit
            DrawnPage.Failed -> Text(stringResource(R.string.reader_cannot_draw))
            is DrawnPage.Done -> Image(current.bitmap.asImageBitmap(), contentDescription = null)
        }
    }
}
