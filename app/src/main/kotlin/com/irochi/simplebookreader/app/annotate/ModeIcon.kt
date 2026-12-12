package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R

/**
 * The picture on the button that goes between reading and annotating. It shows what the book is
 * being used for just now: an open book while it is read, a pencil while it is drawn on.
 */
@Composable
fun ModeIcon(annotating: Boolean) {
    if (annotating) {
        Icon(Icons.Filled.Edit, stringResource(R.string.mode_annotating))
    } else {
        val reading = stringResource(R.string.mode_reading)
        ToolGlyph(Glyph.OPEN_BOOK, modifier = Modifier.size(GLYPH.dp).semantics { contentDescription = reading })
    }
}
