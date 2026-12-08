package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.domain.PageIndex

/** Names UI tests use to find parts of the reader screen. */
object ReaderTags {
    const val PAGE = "reader-page"
    const val PAGE_SLIDER = "reader-page-slider"
    const val PAGE_INDICATOR = "reader-page-indicator"
    const val VIEW_OPTIONS = "reader-view-options"

    fun pageImage(page: PageIndex) = "reader-page-image-${page.pageNumber}"
}
