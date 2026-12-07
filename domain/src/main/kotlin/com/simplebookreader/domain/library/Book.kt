package com.simplebookreader.domain.library

@JvmInline
value class BookId(val value: String) {
    init {
        require(value.isNotBlank()) { "A book id cannot be blank" }
    }
}

/** How many pages a document has. A document always has at least one. */
@JvmInline
value class PageCount(val value: Int) {
    init {
        require(value >= 1) { "A document has at least one page: $value" }
    }
}

enum class BookFormat(private val extension: String) {
    PDF("pdf"),
    EPUB("epub"),
    ;

    companion object {
        /** The format a file name promises, or null when the file is not a book we read. */
        fun ofFileName(fileName: String): BookFormat? {
            val extension = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            return entries.firstOrNull { it.extension == extension }
        }
    }
}

/** A book in the library. [addedAt] is milliseconds since the epoch. */
data class Book(
    val id: BookId,
    val title: String,
    val format: BookFormat,
    val pageCount: PageCount,
    val addedAt: Long,
)
