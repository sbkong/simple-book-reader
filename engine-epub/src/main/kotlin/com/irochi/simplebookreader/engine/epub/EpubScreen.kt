package com.irochi.simplebookreader.engine.epub

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi

/** The pages as the screen shows them. */
class EpubScreen internal constructor() {
    private var pages: EpubNavigatorFragment? = null

    internal fun shownIn(fragment: EpubNavigatorFragment) {
        pages = fragment
    }

    /**
     * Has the screen show the pages as they are now. A web page hands what has changed in it to
     * whoever draws it next. Drawn into a picture just after it has moved, it hands the move to
     * the picture, and the screen, which draws another way, is given nothing new: it goes on
     * showing the pages as they were. So the whole page is changed here for two frames, by less
     * than can be seen, and the screen is handed all of it as it is.
     */
    @OptIn(ExperimentalReadiumApi::class)
    fun drawnAnew() {
        val shown = pages?.takeIf { it.isAdded } ?: return
        shown.lifecycleScope.launch { if (shown.evaluateJavascript(CHANGED_ALL_OVER) == null) return@launch }
    }
}

/**
 * In the page: all of it a thousandth fainter for two frames, then as it was. A spot of it
 * changed is not enough: the last page of a chapter stayed as it was on screen with that.
 */
private const val CHANGED_ALL_OVER = """(function() {
  var root = document.documentElement;
  root.style.opacity = '0.999';
  requestAnimationFrame(function() { requestAnimationFrame(function() { root.style.opacity = ''; }); });
  return '';
})()"""
