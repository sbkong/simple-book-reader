package com.irochi.simplebookreader.engine.pdf

import com.irochi.simplebookreader.domain.library.BookUnlocker
import com.irochi.simplebookreader.domain.library.StoredBookFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Rewrites a password protected PDF so that it opens without the password. The password is used
 * once, here, and kept nowhere.
 */
class PdfiumUnlocker(private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : BookUnlocker {
    override suspend fun unlock(file: StoredBookFile, password: String): Boolean = withContext(dispatcher) {
        when (val result = PdfiumDocument.open(file.path, password)) {
            is PdfOpenResult.Opened -> result.document.use { rewrite(it, file.path) }
            PdfOpenResult.PasswordProtected, PdfOpenResult.Corrupted -> false
        }
    }

    /** Writes beside the file and swaps the new one in, so a failure leaves the file as it was. */
    private fun rewrite(open: PdfiumDocument, path: String): Boolean {
        val temporary = File("$path.unlocking")
        val swapped = open.saveUnprotectedTo(temporary.path) && temporary.renameTo(File(path))
        if (!swapped) temporary.delete()
        return swapped
    }
}
