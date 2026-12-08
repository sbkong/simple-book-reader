package com.irochi.simplebookreader.domain.library

/** Sends each kind of book to the engine that reads it. A kind without an engine cannot be read. */
class ProbeByFormat(private val probes: Map<BookFormat, BookProbe>) : BookProbe {
    /** The kinds of book the app can read. */
    val formats: Set<BookFormat> get() = probes.keys

    override suspend fun probe(file: StoredBookFile, format: BookFormat): ProbeResult =
        probes[format]?.probe(file, format) ?: ProbeResult.Corrupted
}
