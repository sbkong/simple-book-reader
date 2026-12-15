package com.irochi.simplebookreader.app.common

import com.irochi.simplebookreader.domain.PageIndex

/** Names UI tests use to find the parts every open book shares. */
object BookTags {
    const val CONTENTS = "book-contents"
    const val BOOKMARK = "book-bookmark"
    const val SEARCH_FIELD = "book-search-field"
    const val FOUND_BAR = "book-found-bar"
    const val FOUND_PREVIOUS = "book-found-previous"
    const val FOUND_NEXT = "book-found-next"
    const val FOUND_CLOSE = "book-found-close"
    const val PROGRESS_SLIDER = "book-progress-slider"
    const val LICENSES_BACK = "licenses-back"
    const val LICENSES_LIST = "licenses-list"
    const val TAB_STRIP = "tab-strip"
    const val TOP_BAR = "book-top-bar"
    const val THEME = "theme-menu"
    const val BAR_STRENGTH = "book-bar-strength"
    const val BAR_STRENGTH_BELOW = "book-bar-strength-below"
    const val TAB_LIBRARY = "tab-library"
    const val TAB = "tab-"
    const val TAB_CLOSE = "tab-close-"

    fun pagePreview(page: PageIndex) = "book-page-preview-${page.pageNumber}"

    /** What the reader drew on a page, as it is shown on that page's small picture. */
    fun previewInk(page: PageIndex) = "book-page-preview-ink-${page.pageNumber}"
}
