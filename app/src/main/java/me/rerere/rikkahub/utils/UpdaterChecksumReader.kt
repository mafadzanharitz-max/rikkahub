package me.rerere.rikkahub.utils

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads updater response metadata with a hard byte limit, even when the HTTP
 * response omits or misreports Content-Length.
 */
internal object BoundedResponseReader {
    const val DEFAULT_MAX_BYTES = 1024L * 1024L

    fun read(input: InputStream, maxBytes: Long = DEFAULT_MAX_BYTES): String {
        require(maxBytes >= 0L) { "Updater response size limit must not be negative" }
        val output = ByteArrayOutputStream(minOf(maxBytes, 8192L).toInt())
        val buffer = ByteArray(8192)
        var totalBytes = 0L

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) {
                // Defend against unusual streams that report no progress for a
                // non-empty read request; a single-byte read must advance or end.
                val next = input.read()
                if (next < 0) break
                require(totalBytes < maxBytes) {
                    "Updater response metadata exceeds the size limit"
                }
                output.write(next)
                totalBytes++
                continue
            }
            require(totalBytes <= maxBytes - count.toLong()) {
                "Updater response metadata exceeds the size limit"
            }
            output.write(buffer, 0, count)
            totalBytes += count
        }

        return String(output.toByteArray(), Charsets.UTF_8)
    }
}

/** Compatibility wrapper for checksum call sites and their focused tests. */
internal object UpdaterChecksumReader {
    const val MAX_BYTES = BoundedResponseReader.DEFAULT_MAX_BYTES

    fun read(input: InputStream, maxBytes: Long = MAX_BYTES): String =
        BoundedResponseReader.read(input, maxBytes)
}
