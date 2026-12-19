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
    const val LOOK_SAMPLE = "look-sample"
    const val LOOK_SAMPLE_SCREEN = "look-sample-screen"
    const val LOOK_AS_IS = "look-as-is"
    const val LOOK_TO_BE = "look-to-be"
    const val SETTINGS_SCREEN = "settings-screen"
    const val SETTINGS_CLOSE = "settings-close"
    const val SETTINGS_SAMPLE = "settings-sample"
    const val SAMPLE_TURN = "settings-sample-turn"
    const val SAMPLE_PEN = "settings-sample-pen"
    const val SAMPLE_PLACE = "settings-sample-place"
    const val PANEL_PIN = "book-panel-pin"
    const val PANEL_CLOSE = "book-panel-close"
    const val PANEL_PINNED = "book-panel-pinned"
    const val PANEL_OVER = "book-panel-over"
    const val PANEL_SCRIM = "book-panel-scrim"
    const val PANEL_TABS = "book-panel-tabs"
    const val SETTINGS_TABS = "settings-tabs"
    const val SETTINGS_CHOICES = "settings-choices"
    const val SETTINGS_RESET = "settings-reset"
    const val SETTINGS_BOOK = "settings-book"
    const val CONTINUE_ASKED = "continue-asked"
    const val PLACE_SIZE = "place-size-"

    fun settingsTab(name: String) = "settings-tab-$name"

    /** A tab of a book's list, by where it is in the row. */
    fun panelTab(position: Int) = "panel-tab-$position"

    /** The half of the switch that shows the settings of one scope: "book" or "all". */
    fun settingsScope(name: String) = "settings-scope-$name"
    const val BAR_STRENGTH = "book-bar-strength"
    const val BAR_STRENGTH_BELOW = "book-bar-strength-below"
    const val TAB_LIBRARY = "tab-library"
    const val TAB = "tab-"
    const val TAB_CLOSE = "tab-close-"

    fun pagePreview(page: PageIndex) = "book-page-preview-${page.pageNumber}"

    /** What the reader drew on a page, as it is shown on that page's small picture. */
    fun previewInk(page: PageIndex) = "book-page-preview-ink-${page.pageNumber}"
}
