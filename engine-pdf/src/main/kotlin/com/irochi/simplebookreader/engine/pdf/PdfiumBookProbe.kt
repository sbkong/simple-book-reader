package com.irochi.simplebookreader.engine.pdf

import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.ProbeResult
import com.irochi.simplebookreader.domain.library.StoredBookFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tells the library whether a stored PDF can be read and how long it is. */
class PdfiumBookProbe(private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : BookProbe {
    override suspend fun probe(file: StoredBookFile, format: BookFormat): ProbeResult {
        require(format == BookFormat.PDF) { "This probe only reads PDF files, not $format" }
        return withContext(dispatcher) {
            when (val result = PdfiumDocument.open(file.path)) {
                is PdfOpenResult.Opened -> result.document.use { ProbeResult.Readable(it.pageCount) }
                PdfOpenResult.PasswordProtected -> ProbeResult.PasswordProtected
                PdfOpenResult.Corrupted -> ProbeResult.Corrupted
            }
        }
    }
}
