package com.simplebookreader.engine.pdf

import android.graphics.Bitmap

/**
 * Raw PDFium calls. PDFium is not thread-safe, so every call must be made while holding this
 * object's monitor; [PdfiumDocument] is the only caller and does so.
 */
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

    @JvmStatic
    external fun render(handle: Long, index: Int, bitmap: Bitmap): Boolean

    @JvmStatic
    external fun close(handle: Long)
}
