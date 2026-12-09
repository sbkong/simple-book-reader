package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.common.AnnotationList
import com.irochi.simplebookreader.app.common.AnnotationListing
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The words of a note can be changed from the list of annotations. */
@RunWith(RobolectricTestRunner::class)
class AnnotationListTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val inFile = PageAnnotation.Note(PageIndex(1), PagePoint(0.2f, 0.3f), "check this")
    private val waiting = PageAnnotation.Note(PageIndex(4), PagePoint(0.5f, 0.5f), "not yet saved")
    private val highlight = PageAnnotation.Highlight(PageIndex(2), emptyList(), InkColor(0x80FFFF00.toInt()))
    private val done = mutableListOf<String>()
    private val drawn = mutableListOf<PageAnnotation>()

    private fun listing() = AnnotationListing(
        saved = listOf(SavedAnnotation(0, inFile), SavedAnnotation(1, highlight)),
        waiting = listOf(waiting),
        onErase = { gone, other ->
            done += "erase ${gone.index}"
            other?.let { drawn += it }
        },
        onDiscard = { gone, other ->
            done += "discard page ${gone.page.pageNumber}"
            other?.let { drawn += it }
        },
    )

    @Test
    fun deletingTakesTheAnnotationAwayAndPutsNothingInItsPlace() {
        listing().lines().forEach { it.onDelete() }

        assertEquals(listOf("erase 0", "erase 1", "discard page 5"), done)
        assertTrue(drawn.isEmpty())
    }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun onlyNotesCanBeRewritten() {
        val lines = listing().lines()

        assertEquals(listOf(true, false, true), lines.map { it.onRewrite != null })
        assertNull(lines.single { it.annotation == highlight }.onRewrite)
    }

    @Test
    fun rewritingASavedNoteTakesItOutOfTheFileAndPinsTheNewWordsInTheSameSpot() {
        listing().lines().first().onRewrite?.invoke("check that")

        assertEquals(listOf("erase 0"), done)
        assertEquals(listOf(inFile.copy(text = "check that")), drawn)
    }

    @Test
    fun rewritingANoteStillWaitingDropsItAndPinsTheNewWords() {
        listing().lines().last().onRewrite?.invoke("saved soon")

        assertEquals(listOf("discard page 5"), done)
        assertEquals(listOf(waiting.copy(text = "saved soon")), drawn)
    }

    @Test
    fun rewritingWithTheSameWordsChangesNothing() {
        listing().lines().first().onRewrite?.invoke("check this")

        assertTrue(done.isEmpty() && drawn.isEmpty())
    }

    @Test
    fun theListOffersToChangeEachNoteAndTheDialogStartsWithItsWords() {
        compose.setContent { AnnotationList(listing()) {} }
        compose.onAllNodesWithContentDescription(text(R.string.note_edit)).assertCountEquals(2)

        compose.onAllNodesWithContentDescription(text(R.string.note_edit))[0].performClick()
        compose.onNodeWithTag(AnnotateTags.NOTE_FIELD).assertTextEquals("check this")
        compose.onNodeWithTag(AnnotateTags.NOTE_FIELD).performTextReplacement("check that")
        compose.onNodeWithText(text(R.string.note_save)).performClick()
        compose.waitForIdle()

        assertEquals(listOf(inFile.copy(text = "check that")), drawn)
        compose.onNodeWithTag(AnnotateTags.NOTE_FIELD).assertDoesNotExist()
    }

    @Test
    fun cancellingLeavesTheNoteAsItWas() {
        compose.setContent { AnnotationList(listing()) {} }

        compose.onAllNodesWithContentDescription(text(R.string.note_edit))[1].performClick()
        compose.onNodeWithText(text(R.string.note_cancel)).performClick()
        compose.waitForIdle()

        assertTrue(done.isEmpty() && drawn.isEmpty())
        compose.onNodeWithTag(AnnotateTags.NOTE_FIELD).assertDoesNotExist()
    }
}
