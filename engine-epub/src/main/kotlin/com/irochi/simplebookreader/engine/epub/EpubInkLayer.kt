package com.irochi.simplebookreader.engine.epub

import android.os.Parcel
import android.os.Parcelable
import androidx.lifecycle.lifecycleScope
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.reading.EpubLocation
import java.util.Locale
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.html.HtmlDecorationTemplate
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/**
 * The lines the reader drew by hand in one open EPUB. Each is drawn inside the page beside the
 * letter it is tied to, so it goes with the text when pages turn and when the text is set anew.
 */
class EpubInkLayer internal constructor() {
    private var lines: List<EpubInk> = emptyList()
    private var pages: EpubNavigatorFragment? = null

    /**
     * False where the lines are drawn by a layer over the pages instead: they are still put into
     * the page, to be found under a finger there, but are not to be seen.
     */
    var seen: Boolean = true
        set(now) {
            field = now
            draw()
        }

    /** On dark pages a line is shown as on dark paper: light and dark change places, a colour stays as it was. */
    internal var dark: Boolean = false
        set(now) {
            field = now
            draw()
        }

    /** Draws these lines on the pages, replacing the ones drawn before. They stay when the pages come back. */
    fun show(drawn: List<EpubInk>) {
        lines = drawn
        draw()
    }

    internal fun shownIn(fragment: EpubNavigatorFragment) {
        pages = fragment
        draw()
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

    /** The lines that pass within [reach] pixels of a spot on the pages, by their ids. */
    @OptIn(ExperimentalReadiumApi::class)
    suspend fun linesAt(x: Float, y: Float, reach: Float): Set<String> {
        val shown = pages?.takeIf { it.isAdded } ?: return emptySet()
        val found = shown.evaluateJavascript("$LINES_AT($x, $y, $reach)")?.let(::answerOf) as? JSONArray
        return found?.let { ids -> (0 until ids.length()).map(ids::getString).toSet() }.orEmpty()
    }

    private fun draw() {
        val shown = pages?.takeIf { it.isAdded } ?: return
        val drawn = lines.mapNotNull { line ->
            line.location.toLocator()?.let { Decoration(line.id, it, InkStyle(line.html(dark, seen))) }
        }
        shown.lifecycleScope.launch { shown.applyDecorations(drawn, group = INK) }
    }

    internal companion object {
        const val INK = "ink"
        const val CSS_SELECTOR = "cssSelector"

        /** How a line drawn by hand is put into the page: as it says itself, at the letter it is tied to. */
        val TEMPLATE = HtmlDecorationTemplate(
            layout = HtmlDecorationTemplate.Layout.BOUNDS,
            width = HtmlDecorationTemplate.Width.WRAP,
            element = { decoration -> (decoration.style as? InkStyle)?.html ?: "<div></div>" },
        )
    }
}

/** A line drawn by hand, as the piece of page it is shown with. */
internal data class InkStyle(val html: String) : Decoration.Style {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) = dest.writeString(html)

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<InkStyle> {
            override fun createFromParcel(source: Parcel) = InkStyle(source.readString().orEmpty())

            override fun newArray(size: Int): Array<InkStyle?> = arrayOfNulls(size)
        }
    }
}

/**
 * The line as a drawing one text size to the unit, with its corner on the corner of its letter:
 * the page lays it out where the letter is and as large as its text is.
 */
internal fun EpubInk.html(dark: Boolean, seen: Boolean = true): String {
    val first = spots.first()
    val rest = spots.drop(1).joinToString("") { " L${it.x.plain()} ${it.y.plain()}" }
    // A single spot still makes a dot: a line to itself with round ends.
    val path = "M${first.x.plain()} ${first.y.plain()}" + rest.ifEmpty { " l0.001 0" }
    val rgb = String.format(Locale.ROOT, "#%06X", color.argb and RGB)
    val strength = ((color.argb ushr ALPHA_SHIFT) / OPAQUE).plain()
    return "<div><svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1 1\" " +
        "style=\"position:absolute;left:0;top:0;width:1rem;height:1rem;overflow:visible;" +
        "${look(seeThrough, dark)}${if (seen) "" else UNSEEN}\">" +
        "<path data-ink=\"$id\" d=\"$path\" fill=\"none\" stroke=\"$rgb\" stroke-opacity=\"$strength\" " +
        "stroke-width=\"${width.plain()}\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/></svg></div>"
}

/** A highlighter's line leaves the letters under it as they were; on dark pages every line is as on dark paper. */
private fun look(seeThrough: Boolean, dark: Boolean): String = when {
    seeThrough && dark -> "mix-blend-mode:screen;"
    seeThrough -> "mix-blend-mode:multiply;"
    dark -> "filter:invert(1) hue-rotate(180deg);"
    else -> ""
}

private fun Float.plain(): String = String.format(Locale.ROOT, "%.3f", this)

/** What a script answered: a page hands text back wrapped once more as text. Null when it answered nothing usable. */
private fun answerOf(raw: String): Any? = try {
    (JSONTokener(raw).nextValue() as? String)?.let { JSONTokener(it).nextValue() }
} catch (unreadable: JSONException) {
    android.util.Log.w("EpubInkLayer", "The page answered something that cannot be read", unreadable)
    null
}

/** Kept in the page and laid out as ever, so that it is found where it lies, but not drawn. */
private const val UNSEEN = "visibility:hidden;"
private const val RGB = 0xFFFFFF
private const val ALPHA_SHIFT = 24
private const val OPAQUE = 255f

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

/**
 * The ids of the drawn lines that pass within a reach of a spot, both given in screen pixels. A
 * line's drawing is one text size to the unit with its corner where the drawing's own box begins,
 * so the spot is brought into the line's own measure and its distance from each stretch taken.
 */
private const val LINES_AT = """(function(px, py, reach) {
  var d = window.devicePixelRatio || 1;
  function apart(x, y, ax, ay, bx, by) {
    var dx = bx - ax, dy = by - ay, long = dx * dx + dy * dy;
    var t = long === 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / long));
    return Math.hypot(x - (ax + t * dx), y - (ay + t * dy));
  }
  var hit = [];
  document.querySelectorAll('path[data-ink]').forEach(function(line) {
    var box = line.ownerSVGElement.getBoundingClientRect();
    if (!box.width) return;
    var x = (px / d - box.left) / box.width, y = (py / d - box.top) / box.width;
    var within = reach / d / box.width + parseFloat(line.getAttribute('stroke-width')) / 2;
    var n = (line.getAttribute('d').match(/-?[0-9.]+/g) || []).map(parseFloat);
    if (n.length < 4) n = n.concat(n);
    for (var i = 0; i + 3 < n.length; i += 2) {
      if (apart(x, y, n[i], n[i + 1], n[i + 2], n[i + 3]) <= within) {
        hit.push(line.getAttribute('data-ink'));
        break;
      }
    }
  });
  return JSON.stringify(hit);
})"""
