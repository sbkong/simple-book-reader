package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LicenseText
import com.irochi.simplebookreader.app.common.LicensesDialog
import com.irochi.simplebookreader.app.common.licenseTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app shows the licences of the work by others it is built on, each with its full text. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class LicensesTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var closed = 0

    @Test
    fun everyTextThatShipsIsListedPdfiumsOwnFirstInOrder() {
        val texts = licenseTexts { folder ->
            if (folder == "licenses/pdfium") listOf("zlib.txt", "freetype.txt", "pdfium.txt") else emptyList()
        }

        assertEquals(
            listOf("PDFium: freetype", "PDFium: pdfium", "PDFium: zlib", "Readium Kotlin Toolkit", "jsoup"),
            texts.map { it.covers }.take(5),
        )
        assertEquals(LicenseText("PDFium: zlib", "licenses/pdfium/zlib.txt"), texts[2])
        assertTrue("the rest share the Apache text", texts.last().covers.startsWith("AndroidX"))
        assertEquals("licenses/apache-2.0.txt", texts.last().file)
    }

    @Test
    fun everyListedTextOutsidePdfiumIsReallyInTheApp() {
        licenseTexts { emptyList() }.forEach { text ->
            val words = context.assets.open(text.file).bufferedReader().use { it.readText() }
            assertTrue("${text.file} has its text", words.length > 500)
        }
    }

    @Test
    fun aLicenceIsReadInFullAndBackReturnsToTheListAndThenCloses() {
        compose.setContent { LicensesDialog { closed++ } }

        compose.onNodeWithText(context.getString(R.string.licenses_title)).assertIsDisplayed()
        // PDFium's many texts come first, so the others may lie below the screen.
        compose.onNodeWithTag(BookTags.LICENSES_LIST).performScrollToNode(hasText("Readium Kotlin Toolkit"))
        compose.onNodeWithText("Readium Kotlin Toolkit").performClick()
        val words = hasText("Copyright (c) 2017, Readium", substring = true)
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(words).fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithTag(BookTags.LICENSES_BACK).performClick()
        compose.onNodeWithTag(BookTags.LICENSES_LIST).assertIsDisplayed()
        assertEquals(0, closed)

        compose.onNodeWithTag(BookTags.LICENSES_BACK).performClick()
        assertEquals(1, closed)
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
