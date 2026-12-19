package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.irochi.simplebookreader.app.common.LocalLookChoice
import com.irochi.simplebookreader.app.common.LocalProposedLook
import com.irochi.simplebookreader.app.common.LookChoice
import com.irochi.simplebookreader.app.sample.LocalSampleOffered

/**
 * Where the app is still being [shaped], lets the sample of its look be opened, and shows
 * everything in [content] in the look chosen there: as it is until the proposed one is tried.
 */
@Composable
internal fun WithLookToTry(shaped: Boolean, content: @Composable () -> Unit) {
    var proposed by rememberSaveable { mutableStateOf(false) }
    val choice = LookChoice(proposed) { proposed = it }.takeIf { shaped }
    CompositionLocalProvider(
        LocalSampleOffered provides shaped,
        LocalLookChoice provides choice,
        LocalProposedLook provides (shaped && proposed),
        content = content,
    )
}
