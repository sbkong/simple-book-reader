package com.irochi.simplebookreader.data

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import com.irochi.simplebookreader.domain.library.OutsideFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream

/** Reads and writes files at places the reader picked, through the system's document access. */
internal class AppOutsideFiles(
    private val resolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher,
) : OutsideFiles {
    override suspend fun write(target: String, content: (OutputStream) -> Unit): Boolean = withContext(dispatcher) {
        try {
            val output = resolver.openOutputStream(Uri.parse(target))
            output?.use(content)
            output != null
        } catch (unwritable: IOException) {
            Log.w(TAG, "Could not write a file the reader asked for", unwritable)
            false
        }
    }

    override suspend fun textOf(source: String): String? = withContext(dispatcher) {
        try {
            resolver.openInputStream(Uri.parse(source))?.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (unreadable: IOException) {
            Log.w(TAG, "Could not read a file the reader picked", unreadable)
            null
        }
    }

    private companion object {
        const val TAG = "AppOutsideFiles"
    }
}
