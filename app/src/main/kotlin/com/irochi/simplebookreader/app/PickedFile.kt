package com.irochi.simplebookreader.app

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.irochi.simplebookreader.domain.library.ImportCandidate

/** Names a picked file the way the picker showed it, so the library can tell what kind of book it is. */
fun candidateFor(resolver: ContentResolver, uri: Uri): ImportCandidate {
    val shownName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
    return ImportCandidate(shownName ?: uri.lastPathSegment.orEmpty(), uri.toString())
}
