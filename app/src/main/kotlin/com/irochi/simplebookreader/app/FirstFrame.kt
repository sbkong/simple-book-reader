package com.irochi.simplebookreader.app

import android.view.View
import android.view.ViewTreeObserver
import com.irochi.simplebookreader.domain.library.OpenTabs

/**
 * Whether the app knows enough to show itself: which books were open, and ([lookRead]) which look
 * was chosen and whether the bars are away. Shown earlier, it would open on an empty screen, in
 * the wrong colours, or with bars that vanish a moment later.
 */
internal fun readyToShow(tabs: OpenTabs?, lookRead: Boolean): Boolean = tabs != null && lookRead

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
