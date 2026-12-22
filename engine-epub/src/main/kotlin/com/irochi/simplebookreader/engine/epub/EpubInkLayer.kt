package com.irochi.simplebookreader.engine.epub

import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.reading.EpubLocation
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/**
 * What the pages of one open EPUB tell of their letters, for the lines the reader draws by hand:
 * which letter stands nearest a spot, where kept letters stand now, and what words lie between
 * two spots. The lines themselves are drawn by a layer over the pages.
 */
class EpubInkLayer internal constructor() {
    private var pages: EpubNavigatorFragment? = null

    internal fun shownIn(fragment: EpubNavigatorFragment) {
        pages = fragment
    }

    /**
     * The letter of the text nearest a spot on the pages, given in pixels from their top left
     * corner. Null when the pages are not on screen or there is no text to be found there.
     */
    @OptIn(ExperimentalReadiumApi::class)
    suspend fun letterAt(x: Float, y: Float): LetterOnScreen? {
        val shown = pages?.takeIf { it.isAdded } ?: return null
        val found = shown.evaluateJavascript("$LETTER_AT($x, $y)")?.let(::answerOf) as? JSONObject
        return found?.let { letter(it, shown.currentLocator.value) }
    }

    /** The letter the page [found], as a place in the book [here] and a box on screen. */
    private fun letter(found: JSONObject, here: Locator): LetterOnScreen {
        val (left, top, size) = listOf("left", "top", "size").map { found.getDouble(it).toFloat() }
        return LetterOnScreen(placeOf(found, here), left, top, size)
    }

    /**
     * Where the letters at [places] stand on the pages just now, in the order asked for, with how
     * the page lies. A letter of another file than the one on screen, or one that cannot be found
     * any more, has no place. Null when the pages are not on screen.
     */
    @OptIn(ExperimentalReadiumApi::class)
    suspend fun lettersNow(places: List<EpubLocation>): LettersNow? {
        val shown = pages?.takeIf { it.isAdded } ?: return null
        val here = shown.currentLocator.value.href.toString()
        val asked = JSONArray(places.map { askedFor(it, here) ?: JSONObject.NULL })
        val answered = shown.evaluateJavascript("$LETTERS_NOW($asked)")?.let(::answerOf) as? JSONObject
        return answered?.let { lettersNow(places, it) }
    }

    /**
     * The words of the text between two spots on the pages, given in pixels from their top left
     * corner, whichever of the two comes first. Null when no words lie between them, or the pages
     * are not on screen.
     */
    @OptIn(ExperimentalReadiumApi::class)
    suspend fun wordsBetween(from: Pair<Float, Float>, to: Pair<Float, Float>): WordsOnScreen? {
        val shown = pages?.takeIf { it.isAdded } ?: return null
        val asked = "$WORDS_BETWEEN(${from.first}, ${from.second}, ${to.first}, ${to.second})"
        val found = shown.evaluateJavascript(asked)?.let(::answerOf) as? JSONObject
        return found?.let { wordsOnScreen(it, shown.currentLocator.value) }
    }

    internal companion object {
        const val CSS_SELECTOR = "cssSelector"
    }
}

/** What a script answered: a page hands text back wrapped once more as text. Null when it answered nothing usable. */
private fun answerOf(raw: String): Any? = try {
    (JSONTokener(raw).nextValue() as? String)?.let { JSONTokener(it).nextValue() }
} catch (unreadable: JSONException) {
    android.util.Log.w("EpubInkLayer", "The page answered something that cannot be read", unreadable)
    null
}

/**
 * Finds the letter nearest a spot given in screen pixels, skipping blanks, and says where its box
 * is, how large the text is, and how to find the letter again: its element, and the letter with
 * the words around it. Where the same words stand more than once in the element, as many more
 * words are given as it takes to tell this place from the others.
 */
private const val LETTER_AT = """(function(px, py) {
  var d = window.devicePixelRatio || 1;
  var at = document.caretRangeFromPoint(px / d, py / d);
  if (!at) return null;
  var node = at.startContainer;
  var offset = at.startOffset;
  if (node.nodeType !== 3) {
    node = document.createTreeWalker(node, NodeFilter.SHOW_TEXT).nextNode();
    offset = 0;
  }
  if (!node || !node.parentElement) return null;
  var text = node.textContent;
  var blank = /\s/;
  var o = Math.min(offset, text.length - 1);
  while (o < text.length - 1 && blank.test(text.charAt(o))) o++;
  while (o > 0 && blank.test(text.charAt(o))) o--;
  if (o < 0 || blank.test(text.charAt(o))) return null;
  var letter = document.createRange();
  letter.setStart(node, o);
  letter.setEnd(node, o + 1);
  var box = letter.getBoundingClientRect();
  var element = node.parentElement;
  var all = element.textContent;
  var index = o;
  var texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
  for (var t = texts.nextNode(); t && t !== node; t = texts.nextNode()) index += t.textContent.length;
  function times(words) {
    var n = 0;
    for (var i = all.indexOf(words); i >= 0; i = all.indexOf(words, i + 1)) n++;
    return n;
  }
  var around = 40, before, after;
  do {
    before = all.substring(Math.max(0, index - around), index);
    after = all.substring(index + 1, index + 1 + around);
    around *= 4;
  } while (times(before + all.charAt(index) + after) > 1 && around < all.length * 4);
  var steps = [];
  for (var e = element; e && e !== document.body && e.parentElement; e = e.parentElement) {
    var nth = 1;
    for (var s = e.previousElementSibling; s; s = s.previousElementSibling) nth++;
    steps.unshift(e.localName + ':nth-child(' + nth + ')');
  }
  return JSON.stringify({
    left: box.left * d,
    top: box.top * d,
    size: parseFloat(getComputedStyle(document.documentElement).fontSize) * d,
    highlight: all.charAt(index),
    before: before,
    after: after,
    css: ['body'].concat(steps).join(' > ')
  });
})"""
