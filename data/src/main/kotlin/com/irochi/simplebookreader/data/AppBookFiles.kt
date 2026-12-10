package com.irochi.simplebookreader.data

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import com.irochi.simplebookreader.domain.library.BEFORE_PAGE_EDIT
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.StoredBookFile
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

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
            // With the book goes the copy kept of it from before its pages were last changed.
            BookFormat.entries.map { fileOf(id, it) }.forEach { file ->
                file.delete()
                File(file.path + BEFORE_PAGE_EDIT).delete()
            }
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

    /** The SHA-256 of the file's contents, read a piece at a time so a large book does not fill memory. */
    override suspend fun fingerprintOf(file: StoredBookFile): String? = withContext(dispatcher) {
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            File(file.path).inputStream().use { input ->
                val piece = ByteArray(PIECE_BYTES)
                var read = input.read(piece)
                while (read >= 0) {
                    digest.update(piece, 0, read)
                    read = input.read(piece)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (unreadable: IOException) {
            Log.w(TAG, "Could not fingerprint a book file", unreadable)
            null
        }
    }

    private fun fileOf(id: BookId, format: BookFormat) = File(folder, "${id.value}.${format.extension}")

    private companion object {
        const val TAG = "AppBookFiles"
        const val PIECE_BYTES = 64 * 1024
    }
}
