package com.irochi.simplebookreader.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.library.CoverImage
import com.irochi.simplebookreader.domain.library.StoredCover
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

// Real image decoding, so a missing file really has no picture.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class CoverImageTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aBookWithoutASavedCoverShowsTheFirstLetterOfItsTitle() {
        compose.setContent { CoverImage(StoredCover(File(context.cacheDir, "none.jpg").path), "Deep Learning") }

        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodesWithTextCount("D") == 1 }
        compose.onNodeWithText("D").assertIsDisplayed()
    }

    @Test
    fun aSavedCoverReplacesTheLetter() {
        val saved = File(context.cacheDir, "cover.jpg")
        saved.outputStream().use {
            Bitmap.createBitmap(36, 54, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, QUALITY, it)
        }

        compose.setContent { CoverImage(StoredCover(saved.path), "Deep Learning") }

        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodesWithTextCount("D") == 0 }
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size

    private companion object {
        const val QUALITY = 90
        const val TIMEOUT_MILLIS = 5_000L
    }
}
