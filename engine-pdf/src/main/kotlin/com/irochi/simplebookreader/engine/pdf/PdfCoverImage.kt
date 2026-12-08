package com.irochi.simplebookreader.engine.pdf

import android.graphics.Bitmap
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.PixelSize

/** The picture that stands for a PDF in the library: its first page, fitted inside [box]. */
suspend fun pdfCoverImage(path: String, box: PixelSize): Bitmap? =
    PdfPageRenderer(path).use { it.render(PageIndex(0), box) }
