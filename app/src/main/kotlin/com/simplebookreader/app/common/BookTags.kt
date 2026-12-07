package com.simplebookreader.app.common

import com.simplebookreader.domain.PageIndex

/** Names UI tests use to find the parts every open book shares. */
object BookTags {
    const val CONTENTS = "book-contents"
    const val BOOKMARK = "book-bookmark"
    const val SEARCH_FIELD = "book-search-field"

    fun pagePreview(page: PageIndex) = "book-page-preview-${page.pageNumber}"
}
