package com.simplebookreader.engine.pdf

import android.graphics.Bitmap

/**
 * Raw PDFium calls. PDFium is not thread-safe, so every call must be made while holding this
 * object's monitor; [PdfiumDocument] is the only caller and does so.
 */
/** Receives outline entries from native code, which calls [add] by name. A page of -1 means the entry leads nowhere. */
internal fun interface OutlineSink {
    fun add(title: String, depth: Int, page: Int)
}

internal object PdfiumNative {
    init {
        System.loadLibrary("sbrpdf")
    }

    /** Returns 0 when the document could not be opened; then ask [lastOpenNeededPassword]. */
    @JvmStatic
    external fun open(path: String, password: String?): Long

    @JvmStatic
    external fun lastOpenNeededPassword(): Boolean

    @JvmStatic
    external fun pageCount(handle: Long): Int

    @JvmStatic
    external fun pageSize(handle: Long, index: Int, out: FloatArray): Boolean

    /**
     * Draws the page onto [bitmap]. [layout] holds four numbers: the page is laid out layout[2] by
     * layout[3] pixels with its corner at (layout[0], layout[1]), and whatever falls on the bitmap is drawn.
     */
    @JvmStatic
    external fun render(handle: Long, index: Int, bitmap: Bitmap, layout: IntArray): Boolean

    /** Writes left, top, right, bottom as fractions of the page into [out]; false when the page is blank. */
    @JvmStatic
    external fun contentBounds(handle: Long, index: Int, out: FloatArray): Boolean

    /** The page's text; positions in it can be passed to [textBoxes]. Null when the page cannot be read. */
    @JvmStatic
    external fun pageText(handle: Long, index: Int): String?

    /** Boxes around [count] characters from [start]: left, top, right, bottom fractions of the page, four per box. */
    @JvmStatic
    external fun textBoxes(handle: Long, index: Int, start: Int, count: Int): FloatArray

    /** Reports every outline entry in reading order to [sink]. */
    @JvmStatic
    external fun outline(handle: Long, sink: OutlineSink)

    @JvmStatic
    external fun close(handle: Long)
}
