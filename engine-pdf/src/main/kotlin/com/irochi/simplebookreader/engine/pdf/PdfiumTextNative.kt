package com.irochi.simplebookreader.engine.pdf

/** Raw PDFium text calls. Like [PdfiumNative], every call must hold that object's monitor. */
internal object PdfiumTextNative {
    init {
        System.loadLibrary("sbrpdf")
    }

    /** The page's text; positions in it can be passed to [textBoxes]. Null when the page cannot be read. */
    @JvmStatic
    external fun pageText(handle: Long, index: Int): String?

    /** Boxes around [count] characters from [start]: left, top, right, bottom fractions of the page, four per box. */
    @JvmStatic
    external fun textBoxes(handle: Long, index: Int, start: Int, count: Int): FloatArray

    /** The position in the page's text of the character at a point (fractions of the page), or -1. */
    @JvmStatic
    external fun charIndexAt(handle: Long, index: Int, x: Float, y: Float): Int
}
