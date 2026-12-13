package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.FoundAmong
import com.irochi.simplebookreader.domain.reading.SearchHit

/**
 * The search match the reader is looking at in an open book. Showing one goes to it and marks
 * it ([goTo]); closing takes the mark away ([onClosed]).
 */
class Finding<T>(private val goTo: (SearchHit<T>) -> Unit, private val onClosed: () -> Unit = {}) {
    var found: FoundAmong<T>? by mutableStateOf(null)
        private set

    fun show(picked: FoundAmong<T>) {
        found = picked
        goTo(picked.hit)
    }

    fun close() {
        found = null
        onClosed()
    }
}

/**
 * A small bar over the top of the page while a search match is being looked at: which match it
 * is of how many, steps to the one before and after, and a way to be done with it. It is there
 * whether or not the other bars are, since it is how the reader gets on with the search.
 */
@Composable
fun <T> BoxScope.FoundBar(finding: Finding<T>) {
    val found = finding.found ?: return
    Surface(
        modifier = Modifier
            .align(Alignment.TopCenter)
            // Under the book's buttons while those float at the top.
            .padding(top = LocalClearTop.current + 8.dp)
            .testTag(BookTags.FOUND_BAR),
        shape = RoundedCornerShape(percent = 50),
        tonalElevation = 3.dp,
        shadowElevation = 2.dp,
    ) {
        Row(Modifier.padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.search_found_of, found.number, found.hits.size))
            Step(BACK, found.previous, finding::show)
            Step(ON, found.next, finding::show)
            IconButton(onClick = finding::close, modifier = Modifier.testTag(BookTags.FOUND_CLOSE)) {
                Icon(Icons.Filled.Close, stringResource(R.string.search_close))
            }
        }
    }
}

/** How one of the two stepping buttons looks and is found. */
private class Stepping(val icon: ImageVector, @param:StringRes val says: Int, val tag: String)

private val BACK =
    Stepping(Icons.AutoMirrored.Filled.KeyboardArrowLeft, R.string.search_previous, BookTags.FOUND_PREVIOUS)
private val ON = Stepping(Icons.AutoMirrored.Filled.KeyboardArrowRight, R.string.search_next, BookTags.FOUND_NEXT)

/** Goes to the match [to]; where there is none in that direction the button is there but does nothing. */
@Composable
private fun <T> Step(look: Stepping, to: FoundAmong<T>?, onShow: (FoundAmong<T>) -> Unit) {
    IconButton(onClick = { to?.let(onShow) }, modifier = Modifier.testTag(look.tag), enabled = to != null) {
        Icon(look.icon, stringResource(look.says))
    }
}
