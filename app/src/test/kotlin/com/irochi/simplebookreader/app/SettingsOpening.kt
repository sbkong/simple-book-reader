package com.irochi.simplebookreader.app

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.irochi.simplebookreader.app.common.BookTags

/**
 * Opens the settings, unless they are open already: the button that opens them is also on the
 * book they show, where it closes them, so it is touched only while there is one of it.
 */
fun ComposeTestRule.openSettings() {
    if (onAllNodesWithTag(BookTags.SETTINGS_SCREEN).fetchSemanticsNodes().isEmpty()) {
        onNodeWithTag(BookTags.THEME).performClick()
        waitForIdle()
    }
}
