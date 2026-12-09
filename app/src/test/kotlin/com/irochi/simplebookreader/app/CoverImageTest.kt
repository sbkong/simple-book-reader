package com.irochi.simplebookreader.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.library.CoverImage
import com.irochi.simplebookreader.app.library.CoverMemory
import com.irochi.simplebookreader.domain.library.StoredCover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    private fun save(file: File, color: Int) = file.outputStream().use {
        Bitmap.createBitmap(36, 54, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            .compress(Bitmap.CompressFormat.PNG, QUALITY, it)
    }

    @Test
    fun aCoverReadOnceIsKeptAndNotReadAgainWhileItsFileStaysTheSame() {
        val file = File(context.cacheDir, "kept.png").also { save(it, Color.RED) }
        val memory = CoverMemory()
        assertNull("nothing is remembered before the first look", memory.remembered(file.path))

        val first = checkNotNull(memory.read(file.path))

        assertSame(first, memory.read(file.path))
        assertSame(first, memory.remembered(file.path))
    }

    @Test
    fun aCoverWhoseFileWasWrittenAnewIsReadAnew() {
        val file = File(context.cacheDir, "changed.png").also { save(it, Color.RED) }
        val memory = CoverMemory()
        val first = checkNotNull(memory.read(file.path))

        save(file, Color.BLUE)
        file.setLastModified(file.lastModified() + A_MINUTE)
        val second = checkNotNull(memory.read(file.path))

        assertEquals(Color.RED, first.getPixel(1, 1))
        assertEquals(Color.BLUE, second.getPixel(1, 1))
        assertSame(second, memory.remembered(file.path))
    }

    @Test
    fun aCoverThatIsNotThereIsNotRemembered() {
        val memory = CoverMemory()
        val nowhere = File(context.cacheDir, "never-saved.png").path

        assertNull(memory.read(nowhere))
        assertNull(memory.remembered(nowhere))
    }

    @Test
    fun whenThereIsNoRoomTheCoverLeastLatelyShownGoesFirst() {
        val files = listOf("a", "b", "c").map { File(context.cacheDir, "$it.png") }
        files.forEach { save(it, Color.RED) }
        val one = checkNotNull(BitmapFactory.decodeFile(files[0].path)).byteCount
        val memory = CoverMemory(maxBytes = one * 2)

        files.forEach { memory.read(it.path) }

        assertNull(memory.remembered(files[0].path))
        assertNotNull(memory.remembered(files[1].path))
        assertNotNull(memory.remembered(files[2].path))
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size

    private companion object {
        const val QUALITY = 90
        const val A_MINUTE = 60_000L
        const val TIMEOUT_MILLIS = 5_000L
    }
}
