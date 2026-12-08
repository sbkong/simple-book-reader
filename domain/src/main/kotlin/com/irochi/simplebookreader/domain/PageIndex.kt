package com.irochi.simplebookreader.domain

/** Zero-based position of a page in a document. Readers see [pageNumber], which starts at 1. */
@JvmInline
value class PageIndex(val value: Int) {
    init {
        require(value >= 0) { "A page index cannot be negative: $value" }
    }

    val pageNumber: Int get() = value + 1

    companion object {
        fun ofPageNumber(pageNumber: Int): PageIndex = PageIndex(pageNumber - 1)
    }
}
