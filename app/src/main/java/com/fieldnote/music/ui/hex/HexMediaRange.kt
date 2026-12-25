package com.fieldnote.music.ui.hex

import java.io.FilterInputStream
import java.io.InputStream

private val singleRange = Regex("bytes=([0-9]*)-([0-9]*)", RegexOption.IGNORE_CASE)

/** Chromium asks for open-ended or bounded byte ranges when seeking a local movie. */
internal fun mediaRange(header: String?, size: Long): LongRange? {
    if (size <= 0) return null
    if (header == null) return 0L until size
    val (left, right) = singleRange.matchEntire(header.trim())?.destructured ?: return null
    if (left.isEmpty()) {
        val count = right.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return (size - count).coerceAtLeast(0L) until size
    }
    val start = left.toLongOrNull()?.takeIf { it < size } ?: return null
    val end = if (right.isEmpty()) size - 1L else right.toLongOrNull() ?: return null
    return if (end < start) null else start..end.coerceAtMost(size - 1L)
}

/** Reads are limited even on a provider returning a slice of a larger backing file. */
internal class HexMediaBody(stream: InputStream, private var remaining: Long) : FilterInputStream(stream) {
    override fun read(): Int {
        if (remaining <= 0L) return -1
        return super.read().also { if (it != -1) remaining-- }
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (remaining <= 0L) return -1
        return super.read(b, off, minOf(len.toLong(), remaining).toInt())
            .also { if (it > 0) remaining -= it }
    }

    override fun skip(n: Long) = super.skip(n.coerceIn(0L, remaining)).also { remaining -= it }
    override fun available() = minOf(super.available().toLong(), remaining).toInt()
    override fun markSupported() = false
    override fun reset(): Unit = throw java.io.IOException("Reopen the requested range")
}
