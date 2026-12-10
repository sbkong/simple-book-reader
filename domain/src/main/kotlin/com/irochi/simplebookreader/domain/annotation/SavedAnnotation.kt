package com.irochi.simplebookreader.domain.annotation

/**
 * An annotation that is in the book's file. [index] is its position among the page's annotations.
 */
data class SavedAnnotation(val index: Int, val annotation: PageAnnotation) {
    /** Where it sits in the file, for remembering it once the reader has erased it. */
    val mark: FileMark get() = FileMark(annotation.page, index)
}
