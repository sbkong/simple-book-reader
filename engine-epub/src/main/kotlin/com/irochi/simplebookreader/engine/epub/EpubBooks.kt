package com.irochi.simplebookreader.engine.epub

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeResult
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.encryption.encryption
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.publication.services.coverFitting
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.publication.services.search.StringSearchService
import org.readium.r2.shared.publication.services.search.searchServiceFactory
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File

/** Opens EPUB files with the Readium toolkit and answers what the library needs to know about them. */
class EpubBooks(
    context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookProbe {
    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
    private val opener = PublicationOpener(
        DefaultPublicationParser(context.applicationContext, httpClient, assetRetriever, pdfFactory = null),
    )

    /** Opens the file as an EPUB, or returns null when it is not one that can be read. Close it when done. */
    @OptIn(ExperimentalReadiumApi::class)
    suspend fun open(path: String): Publication? = withContext(dispatcher) {
        val asset = assetRetriever.retrieve(File(path)).getOrNull() ?: return@withContext null
        val publication = opener.open(
            asset = asset,
            allowUserInteraction = false,
            // Readium only searches a book when a search service is attached as it opens.
            onCreatePublication = { servicesBuilder.searchServiceFactory = StringSearchService.createDefaultFactory() },
        ).getOrNull()
        when {
            publication == null -> {
                asset.close()
                null
            }
            publication.conformsTo(Publication.Profile.EPUB) -> publication
            else -> {
                publication.close()
                null
            }
        }
    }

    /** Opens the book for reading from [start], or from the beginning. Null when the file cannot be read. */
    suspend fun read(path: String, start: EpubLocation?): EpubReading? = open(path)?.let { EpubReading(it, start) }

    /**
     * An EPUB has no fixed pages, so its length is counted in Readium positions: evenly sized
     * steps through the text that do not change with the font size.
     */
    override suspend fun probe(file: StoredBookFile, format: BookFormat): ProbeResult {
        require(format == BookFormat.EPUB) { "This probe only reads EPUB files, not $format" }
        val publication = open(file.path) ?: return ProbeResult.Corrupted
        return publication.thenClose {
            if (it.lockedByItsSeller()) ProbeResult.RightsProtected else ProbeResult.Readable(it.length())
        }
    }

    /** The picture that stands for the book in the library: its cover image fitted inside [box], if it has one. */
    suspend fun coverImage(file: StoredBookFile, box: PixelSize): Bitmap? =
        open(file.path)?.thenClose { it.coverFitting(Size(box.width, box.height)) }
}

private suspend fun Publication.length() = PageCount(positions().size.coerceAtLeast(1))

/**
 * Whether the text itself is encrypted (DRM). Readium knows the common schemes; for the others,
 * a chapter marked as encrypted is the sign. Scrambled fonts alone are ordinary and do not count.
 */
private fun Publication.lockedByItsSeller(): Boolean =
    isRestricted || readingOrder.any { it.properties.encryption != null }

private inline fun <R> Publication.thenClose(use: (Publication) -> R): R =
    try {
        use(this)
    } finally {
        close()
    }
