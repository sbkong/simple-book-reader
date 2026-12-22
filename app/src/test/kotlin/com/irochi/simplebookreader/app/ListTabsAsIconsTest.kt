package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.BookPanel
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.LocalPlacesChoice
import com.irochi.simplebookreader.app.common.PanelTab
import com.irochi.simplebookreader.app.common.PlacesChoice
import com.irochi.simplebookreader.domain.reading.PanelPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The tabs of a book's list are named, or pictures where the reader has them so: pictures share
 * the width of the list evenly, so that all of them are in sight however narrow the list is.
 */
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class ListTabsAsIconsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val names = listOf(
        R.string.book_contents,
        R.string.book_bookmarks,
        R.string.book_search,
        R.string.book_pages_tab,
        R.string.book_annotations,
    )
    private val pictures =
        listOf(LineIcons.Contents, LineIcons.Bookmark, LineIcons.Search, LineIcons.Pages, LineIcons.Edit)

    /** A list as narrow as a list can be, with the five tabs of a paged book; each shows its own name. */
    private fun show(asIcons: Boolean) {
        compose.setContent {
            MaterialTheme {
                val places = PlacesChoice(PanelPlaces(tabsAsIcons = asIcons)) {}
                CompositionLocalProvider(LocalPlacesChoice provides places) {
                    val tabs = names.zip(pictures) { name, picture -> PanelTab(name, picture) { Text("under $name") } }
                    Column(Modifier.width(NARROW.dp)) { BookPanel(tabs) }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun asTheyComeTheTabsAreNamed() {
        show(asIcons = false)

        names.forEach { compose.onNodeWithText(text(it)).assertExists() }
        compose.onNodeWithText(text(R.string.book_bookmarks)).performClick()
        compose.onNodeWithText("under ${R.string.book_bookmarks}").assertIsDisplayed()
    }

    @Test
    fun asIconsEveryTabIsInSightOnTheNarrowestListAndIsStillCalledByItsName() {
        show(asIcons = true)

        val row = compose.onNodeWithTag(BookTags.PANEL_TABS).fetchSemanticsNode().boundsInRoot
        names.forEach { name ->
            compose.onNodeWithText(text(name)).assertDoesNotExist()
            val shown = compose.onNodeWithContentDescription(text(name)).assertIsDisplayed()
            val tab = shown.fetchSemanticsNode().boundsInRoot
            assertTrue("${text(name)} is within the row: $tab", tab.left >= row.left && tab.right <= row.right)
            assertEquals("each a fifth of the row", row.width / names.size, tab.width, 1f)
        }
    }

    @Test
    fun aTabShownAsAnIconIsChosenByTouchingIt() {
        show(asIcons = true)

        compose.onNodeWithContentDescription(text(R.string.book_search)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("under ${R.string.book_search}").assertIsDisplayed()
        compose.onNodeWithTag(BookTags.panelTab(2)).assertIsSelected()
    }

    private companion object {
        const val NARROW = 240
    }
}
