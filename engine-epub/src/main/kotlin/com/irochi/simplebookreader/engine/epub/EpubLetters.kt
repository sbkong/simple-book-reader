package com.irochi.simplebookreader.engine.epub

import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.PageLying
import com.irochi.simplebookreader.domain.annotation.ScreenBox
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.reading.EpubLocation
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator

/**
 * How a kept letter is asked for in the page on screen: its element, the letter, and the words
 * around it. Null for a letter of another file than [here], the one on screen: asked for there,
 * its words might well be found, in a text they do not belong to.
 */
internal fun askedFor(place: EpubLocation, here: String): JSONObject? {
    val locator = place.toLocator()?.takeIf { it.href.toString() == here }
    val css = locator?.locations?.otherLocations?.get(EpubInkLayer.CSS_SELECTOR) as? String
    val letter = locator?.text?.highlight
    if (css == null || letter == null) return null
    return JSONObject()
        .put("css", css)
        .put("highlight", letter)
        .put("before", locator.text.before.orEmpty())
        .put("after", locator.text.after.orEmpty())
}

/** What the page [answered] when asked where the letters at [places] stand, as letters on screen. */
internal fun lettersNow(places: List<EpubLocation>, answered: JSONObject): LettersNow {
    val size = answered.getDouble("size").toFloat()
    val corners = answered.getJSONArray("corners")
    val letters = places.mapIndexed { index, place ->
        (corners.opt(index) as? JSONArray)?.let { corner ->
            LetterOnScreen(place, corner.getDouble(0).toFloat(), corner.getDouble(1).toFloat(), size)
        }
    }
    fun told(name: String) = answered.getDouble(name).toFloat()
    return LettersNow(letters, PageLying(told("sx"), told("w"), told("h"), size, told("sw")))
}

/** The place in the book of something the page [found], in the file [here] is at: its element and its words. */
internal fun placeOf(found: JSONObject, here: Locator): EpubLocation {
    val place = here.copy(
        locations = here.locations.copy(otherLocations = mapOf(EpubInkLayer.CSS_SELECTOR to found.getString("css"))),
        text = Locator.Text(found.getString("before"), found.getString("highlight"), found.getString("after")),
    )
    return place.toLocation()
}

/** The words the page [found] between two spots, with the boxes around them on screen. */
internal fun wordsOnScreen(found: JSONObject, here: Locator): WordsOnScreen {
    val boxes = found.getJSONArray("boxes")
    val onScreen = (0 until boxes.length()).map { index ->
        val edges = (0 until BOX_EDGES).map { boxes.getJSONArray(index).getDouble(it).toFloat() }
        ScreenBox(edges[0], edges[1], edges[2], edges[BOX_EDGES - 1])
    }
    return WordsOnScreen(placeOf(found, here), found.getString("highlight"), onScreen)
}

private const val BOX_EDGES = 4

/** In the page: how a spot's element is found again, as a path of nth children from the body. */
private const val PATH_TO = """function pathTo(element) {
    var steps = [];
    for (var e = element; e && e !== document.body && e.parentElement; e = e.parentElement) {
      var nth = 1;
      for (var s = e.previousElementSibling; s; s = s.previousElementSibling) nth++;
      steps.unshift(e.localName + ':nth-child(' + nth + ')');
    }
    return ['body'].concat(steps).join(' > ');
  }"""

/**
 * Where each letter asked for stands now, in screen pixels from the page's top left corner: found
 * by its element and the words around it, as it was kept. Null for one not asked for here or not
 * found. With that, how the page lies: the size of its text, how far it is scrolled, how large it
 * is on screen and how wide in all.
 */
internal const val LETTERS_NOW = """(function(asked) {
  var d = window.devicePixelRatio || 1;
  var corners = asked.map(function(a) {
    var element = a && document.querySelector(a.css);
    if (!element) return null;
    var at = element.textContent.indexOf(a.before + a.highlight + a.after);
    if (at < 0) return null;
    var left = at + a.before.length;
    var texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
    var node = texts.nextNode();
    while (node && left >= node.textContent.length) { left -= node.textContent.length; node = texts.nextNode(); }
    if (!node) return null;
    var letter = document.createRange();
    letter.setStart(node, left);
    letter.setEnd(node, left + 1);
    var box = letter.getBoundingClientRect();
    return [box.left * d, box.top * d];
  });
  return JSON.stringify({
    corners: corners,
    size: parseFloat(getComputedStyle(document.documentElement).fontSize) * d,
    sx: window.scrollX * d,
    w: window.innerWidth * d,
    h: window.innerHeight * d,
    sw: document.documentElement.scrollWidth * d
  });
})"""

/**
 * The words between two spots given in screen pixels, whichever comes first in the text: what
 * they say, their element and the words around them, enough of those to tell this place from any
 * other where the same words stand, and the boxes around them on screen. Null when there are no
 * words between the spots.
 */
internal const val WORDS_BETWEEN = """(function(x1, y1, x2, y2) {
  var d = window.devicePixelRatio || 1;
  var one = document.caretRangeFromPoint(x1 / d, y1 / d);
  var other = document.caretRangeFromPoint(x2 / d, y2 / d);
  if (!one || !other) return null;
  var first = one.compareBoundaryPoints(Range.START_TO_START, other) <= 0 ? one : other;
  var last = first === one ? other : one;
  if (first.startContainer.nodeType !== 3 || last.startContainer.nodeType !== 3) return null;
  var words = document.createRange();
  words.setStart(first.startContainer, first.startOffset);
  words.setEnd(last.startContainer, last.startOffset);
  var said = words.toString();
  if (!said.trim()) return null;
  var element = words.commonAncestorContainer;
  if (element.nodeType !== 1) element = element.parentElement;
  var all = element.textContent;
  var index = first.startOffset;
  var texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
  for (var t = texts.nextNode(); t && t !== first.startContainer; t = texts.nextNode()) index += t.textContent.length;
  function times(text) {
    var n = 0;
    for (var i = all.indexOf(text); i >= 0; i = all.indexOf(text, i + 1)) n++;
    return n;
  }
  var around = 40, before, after;
  do {
    before = all.substring(Math.max(0, index - around), index);
    after = all.substring(index + said.length, index + said.length + around);
    around *= 4;
  } while (times(before + said + after) > 1 && around < all.length * 4);
  $PATH_TO
  var boxes = [];
  Array.prototype.forEach.call(words.getClientRects(), function(box) {
    if (box.width > 0 && box.height > 0) boxes.push([box.left * d, box.top * d, box.right * d, box.bottom * d]);
  });
  return JSON.stringify({ css: pathTo(element), highlight: said, before: before, after: after, boxes: boxes });
})"""
