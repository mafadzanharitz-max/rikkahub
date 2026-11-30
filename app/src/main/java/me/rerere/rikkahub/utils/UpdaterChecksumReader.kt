package me.rerere.rikkahub.utils

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads updater checksum metadata with a hard byte limit, even when the HTTP
 * response omits or misreports Content-Length.
 */
internal object UpdaterChecksumReader {
    const val MAX_BYTES = 1024L * 1024L

    fun read(input: InputStream, maxBytes: Long = MAX_BYTES): String {
        require(maxBytes >= 0L) { "Checksum size limit must not be negative" }
        val output = ByteArrayOutputStream(minOf(maxBytes, 8192L).toInt())
        val buffer = ByteArray(8192)
        var totalBytes = 0L

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(totalBytes <= maxBytes - count.toLong()) {
                "Checksum file exceeds the size limit"
            }
            output.write(buffer, 0, count)
            totalBytes += count
        }

        return String(output.toByteArray(), Charsets.UTF_8)
    }
}
