package com.irochi.simplebookreader.app

import android.view.View
import android.view.ViewTreeObserver
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.reading.ReaderTheme

/**
 * Whether the app knows enough to show itself: which books were open and which look was chosen.
 * Shown earlier, it would open on an empty screen or in the wrong colours for a moment.
 */
internal fun readyToShow(tabs: OpenTabs?, theme: ReaderTheme?): Boolean = tabs != null && theme != null

/**
 * Keeps [content] from being drawn until [ready] says so. Until then the system goes on showing
 * what it showed while the app was starting, instead of an empty window.
 */
internal fun holdFirstFrameUntil(content: View, ready: () -> Boolean) {
    content.viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val drawNow = ready()
                if (drawNow) content.viewTreeObserver.removeOnPreDrawListener(this)
                return drawNow
            }
        },
    )
}
