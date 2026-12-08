package com.irochi.simplebookreader.domain.annotation

/**
 * An annotation that is in the book's file. [index] is its position among the page's annotations
 * at the moment it was read; it changes when an earlier one is removed, so read again after erasing.
 */
data class SavedAnnotation(val index: Int, val annotation: PageAnnotation)
