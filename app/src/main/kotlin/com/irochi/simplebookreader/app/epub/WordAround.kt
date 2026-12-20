package com.irochi.simplebookreader.app.epub

import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.reading.EpubLocation
import org.json.JSONException
import org.json.JSONObject

/**
 * The word this letter stands in, as words the reader wants to write a note about. A letter's
 * place tells the letter and the text before and after it; the word is the letter with whatever
 * stands against it on either side, and its place is the letter's, widened to the word. Null for
 * a space, which is part of no word, and for a place that does not tell its text.
 */
internal fun LetterOnScreen.wordAround(): MarkedText? {
    val place = placeRead(location.locator)
    val text = place?.optJSONObject(TEXT)?.takeIf { it.optString(HIGHLIGHT).isNotBlank() } ?: return null
    val before = text.optString(BEFORE)
    val after = text.optString(AFTER)
    val head = before.takeLastWhile { !it.isWhitespace() }
    val tail = after.takeWhile { !it.isWhitespace() }
    val word = head + text.optString(HIGHLIGHT) + tail
    val widened = JSONObject()
        .put(BEFORE, before.dropLast(head.length))
        .put(HIGHLIGHT, word)
        .put(AFTER, after.drop(tail.length))
    val there = EpubLocation(place.put(TEXT, widened).toString(), location.progress)
    return MarkedText(there, word, chapter = null, wantsNote = true)
}

private fun placeRead(locator: String): JSONObject? = try {
    JSONObject(locator)
} catch (expectedForNoPlace: JSONException) {
    android.util.Log.w("WordAround", "A letter's place cannot be read", expectedForNoPlace)
    null
}

private const val TEXT = "text"
private const val BEFORE = "before"
private const val HIGHLIGHT = "highlight"
private const val AFTER = "after"
