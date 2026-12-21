package me.rerere.workspace

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Enforces a byte ceiling while streaming imports. The read that crosses the limit is
 * rejected before the caller can write that chunk to its destination.
 */
internal class BoundedInputStream(
    input: InputStream,
    private val maxBytes: Long,
) : FilterInputStream(input) {
    private var bytesRead = 0L

    init {
        require(maxBytes >= 0L) { "Maximum import size cannot be negative" }
    }

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) account(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(buffer, offset, length)
        if (count > 0) account(count.toLong())
        return count
    }

    private fun account(count: Long) {
        if (bytesRead > maxBytes - count) {
            throw IOException("Imported file exceeds the $maxBytes byte limit")
        }
        bytesRead += count
    }
}
