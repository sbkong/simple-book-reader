package com.irochi.simplebookreader.app.common

import com.irochi.simplebookreader.domain.PageIndex

/** Names UI tests use to find the parts every open book shares. */
object BookTags {
    const val CONTENTS = "book-contents"
    const val BOOKMARK = "book-bookmark"
    const val SEARCH_FIELD = "book-search-field"
    const val LICENSES_BACK = "licenses-back"
    const val LICENSES_LIST = "licenses-list"
    const val SEARCH_EXACT = "book-search-exact"
    const val TAB_STRIP = "tab-strip"
    const val THEME = "theme-menu"
    const val TAB_LIBRARY = "tab-library"
    const val TAB = "tab-"
    const val TAB_CLOSE = "tab-close-"

    fun pagePreview(page: PageIndex) = "book-page-preview-${page.pageNumber}"
}
