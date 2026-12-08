package com.irochi.simplebookreader.data

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.StoredBookFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Keeps the library's copies of book files in a folder of the app's private storage. */
internal class AppBookFiles(
    private val folder: File,
    private val resolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher,
) : BookFiles {
    override suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile? =
        withContext(dispatcher) {
            val target = fileOf(id, format)
            folder.mkdirs()
            try {
                val input = resolver.openInputStream(Uri.parse(candidate.source)) ?: return@withContext null
                input.use { source -> target.outputStream().use { source.copyTo(it) } }
                StoredBookFile(target.path)
            } catch (unreadable: IOException) {
                target.delete()
                Log.w(TAG, "Could not read ${candidate.fileName}", unreadable)
                null
            }
        }

    override suspend fun delete(id: BookId) {
        withContext(dispatcher) {
            BookFormat.entries.forEach { fileOf(id, it).delete() }
        }
    }

    override suspend fun copyOut(id: BookId, format: BookFormat, target: String): Boolean = withContext(dispatcher) {
        try {
            val output = resolver.openOutputStream(Uri.parse(target))
            if (output == null) {
                false
            } else {
                output.use { fileOf(id, format).inputStream().use { book -> book.copyTo(it) } }
                true
            }
        } catch (unwritable: IOException) {
            Log.w(TAG, "Could not copy ${id.value} out", unwritable)
            false
        }
    }

    override fun locate(id: BookId, format: BookFormat) = StoredBookFile(fileOf(id, format).path)

    private fun fileOf(id: BookId, format: BookFormat) = File(folder, "${id.value}.${format.extension}")

    private companion object {
        const val TAG = "AppBookFiles"
    }
}
