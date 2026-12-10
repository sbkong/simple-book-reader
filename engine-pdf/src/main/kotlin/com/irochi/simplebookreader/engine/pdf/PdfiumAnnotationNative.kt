package com.irochi.simplebookreader.engine.pdf

/** Receives a page's annotations from native code, which calls [add] by name. */
internal fun interface AnnotationSink {
    /**
     * [kind] is 0 for a pen line, 1 for a highlight, 2 for a note. [numbers] holds the line width
     * first and then the geometry, which like [text] depends on the kind.
     */
    fun add(index: Int, kind: Int, argb: Int, numbers: FloatArray, text: String?)
}

/** Raw PDFium annotation calls. Like [PdfiumNative], every call must hold that object's monitor. */
internal object PdfiumAnnotationNative {
    init {
        System.loadLibrary("sbrpdf")
    }

    @JvmStatic
    /** [widths] is the line's width at each point, or null for a line [width] wide all along. */
    @Suppress("LongParameterList") // mirrors the native function
    external fun addInk(
        handle: Long,
        page: Int,
        points: FloatArray,
        argb: Int,
        width: Float,
        widths: FloatArray?,
    ): Boolean

    @JvmStatic
    external fun addHighlight(handle: Long, page: Int, boxes: FloatArray, argb: Int): Boolean

    @JvmStatic
    external fun addNote(handle: Long, page: Int, x: Float, y: Float, text: String): Boolean

    @JvmStatic
    external fun list(handle: Long, page: Int, sink: AnnotationSink)

    @JvmStatic
    external fun remove(handle: Long, page: Int, annotation: Int): Boolean

    /** Marks an annotation of the open document as hidden, or not; the file is not touched. */
    @JvmStatic
    external fun setHidden(handle: Long, page: Int, annotation: Int, hidden: Boolean): Boolean

    @JvmStatic
    external fun save(handle: Long, path: String): Boolean

    /** Like [save], but the new file opens without the password this document needed. */
    @JvmStatic
    external fun saveUnprotected(handle: Long, path: String): Boolean
}
