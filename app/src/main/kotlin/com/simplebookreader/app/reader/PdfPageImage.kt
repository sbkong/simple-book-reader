package com.simplebookreader.app.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import com.simplebookreader.app.R
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.StoredBookFile

private sealed interface PageImage {
    data object Drawing : PageImage

    data object Failed : PageImage

    data class Drawn(val bitmap: Bitmap) : PageImage
}

/** Shows one page of a stored PDF, scaled to fit the space it is given. */
@Composable
fun PdfPageImage(file: StoredBookFile, page: PageIndex, contentDescription: String?, modifier: Modifier = Modifier) {
    val renderer = remember(file) { PdfPageRenderer(file) }
    DisposableEffect(renderer) { onDispose { renderer.close() } }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val image by produceState<PageImage>(PageImage.Drawing, renderer, page, width, height) {
            value = renderer.render(page, width, height)?.let { PageImage.Drawn(it) } ?: PageImage.Failed
        }
        when (val current = image) {
            PageImage.Drawing -> Unit
            PageImage.Failed -> Text(stringResource(R.string.reader_cannot_draw))
            is PageImage.Drawn -> Image(current.bitmap.asImageBitmap(), contentDescription)
        }
    }
}
