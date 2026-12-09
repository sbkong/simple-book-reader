package com.irochi.simplebookreader.app.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.irochi.simplebookreader.domain.library.StoredCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Shows a book's saved cover image, or the first letter of its title while there is none. */
@Composable
fun CoverImage(cover: StoredCover, title: String, modifier: Modifier = Modifier, memory: CoverMemory = SHOWN) {
    // What was shown before is shown at once; the file is still looked at, in case it changed.
    val image by produceState(memory.remembered(cover.path), cover) {
        value = withContext(Dispatchers.IO) { memory.read(cover.path) }
    }
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        val saved = image
        if (saved == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(title.take(1), style = MaterialTheme.typography.displayMedium)
            }
        } else {
            Image(saved.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop)
        }
    }
}

/**
 * The cover pictures shown lately, so scrolling the library or coming back to it does not read
 * every file again. A cover whose file was written anew is read anew.
 */
class CoverMemory(maxBytes: Int = MEMORY_BYTES) {
    private class Kept(val picture: Bitmap, val savedAt: Long)

    private val kept = object : LruCache<String, Kept>(maxBytes) {
        override fun sizeOf(key: String, value: Kept): Int = value.picture.byteCount
    }

    /** The picture last read from this file, without looking at the file. */
    fun remembered(path: String): Bitmap? = kept[path]?.picture

    /** The picture in the file as it is now, or null when there is none. Reads files: not for the main thread. */
    fun read(path: String): Bitmap? {
        val savedAt = File(path).lastModified()
        val known = kept[path]?.takeIf { it.savedAt == savedAt }
        return known?.picture ?: pictureIn(path, savedAt).also { keep(path, it, savedAt) }
    }

    /** A file that is not there has no time of saving, and is not even tried: trying leaves an error in the log. */
    private fun pictureIn(path: String, savedAt: Long): Bitmap? =
        if (savedAt == NOT_THERE) null else BitmapFactory.decodeFile(path)

    private fun keep(path: String, picture: Bitmap?, savedAt: Long) {
        if (picture == null) kept.remove(path) else kept.put(path, Kept(picture, savedAt))
    }
}

// About forty covers of the size the library saves.
private const val MEMORY_BYTES = 32 * 1024 * 1024
private const val NOT_THERE = 0L
private val SHOWN = CoverMemory()
