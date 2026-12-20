package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.epub.wordAround
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.reading.EpubLocation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The word a letter stands in, as words to write a note about. */
@RunWith(RobolectricTestRunner::class)
class WordAroundTest {
    /** A letter of the page as the pages tell of it: its element, itself, and the text before and after it. */
    private fun letter(before: String, itself: String, after: String): LetterOnScreen {
        val text = JSONObject().put("before", before).put("highlight", itself).put("after", after)
        val place = JSONObject()
            .put("href", "c1.xhtml")
            .put("locations", JSONObject().put("cssSelector", "body > p:nth-child(2)"))
            .put("text", text)
        return LetterOnScreen(EpubLocation(place.toString(), 0.25f), 100f, 200f, 20f)
    }

    @Test
    fun theWordIsTheLetterWithWhatStandsAgainstItOnEitherSideAndItsPlaceIsTheLettersWidened() {
        val noted = checkNotNull(letter("The quick br", "o", "wn fox jumps").wordAround())

        assertEquals("brown", noted.text)
        assertTrue("a note is asked for", noted.wantsNote)
        assertEquals(0.25f, noted.location.progress)
        val place = JSONObject(noted.location.locator)
        assertEquals("c1.xhtml", place.getString("href"))
        assertEquals("body > p:nth-child(2)", place.getJSONObject("locations").getString("cssSelector"))
        val text = place.getJSONObject("text")
        assertEquals("The quick ", text.getString("before"))
        assertEquals("brown", text.getString("highlight"))
        assertEquals(" fox jumps", text.getString("after"))
    }

    @Test
    fun aWordAtTheVeryBeginningOrEndOfWhatIsKnownOfTheTextIsAsMuchOfItAsIsKnown() {
        assertEquals("fox", letter("", "f", "ox").wordAround()?.text)
        assertEquals("가나다", letter("앞 가", "나", "다\n뒤").wordAround()?.text)
        assertEquals("x", letter("a ", "x", " b").wordAround()?.text)
    }

    @Test
    fun aSpaceIsNoWordAndAPlaceThatCannotBeReadHasNone() {
        assertNull(letter("quick", " ", "brown").wordAround())
        assertNull(LetterOnScreen(EpubLocation("not a place", 0f), 0f, 0f, 20f).wordAround())
        assertNull(LetterOnScreen(EpubLocation("{\"href\":\"c1.xhtml\"}", 0f), 0f, 0f, 20f).wordAround())
    }
}
