package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream

class UpdaterChecksumReaderTest {
    @Test
    fun readsChecksumWithinLimit() {
        val text = "0123456789abcdef  app.apk\n"
        assertEquals(
            text,
            UpdaterChecksumReader.read(ByteArrayInputStream(text.toByteArray()), text.length.toLong())
        )
    }

    @Test
    fun rejectsStreamThatExceedsLimitEvenWithoutContentLength() {
        try {
            UpdaterChecksumReader.read(ByteArrayInputStream(ByteArray(1025)), 1024L)
            fail("Expected checksum size limit to be enforced")
        } catch (_: IllegalArgumentException) {
            // Expected: the actual streamed byte count is bounded.
        }
    }

    @Test
    fun acceptsEmptyChecksumBodyAtReaderLayer() {
        assertEquals("", UpdaterChecksumReader.read(ByteArrayInputStream(ByteArray(0))))
    }

    @Test
    fun boundsGeneralUpdaterMetadataWithoutContentLength() {
        val text = """{"version":"3.3.1","changelog":"ok"}"""
        assertEquals(
            text,
            BoundedResponseReader.read(ByteArrayInputStream(text.toByteArray()), text.toByteArray().size.toLong())
        )
        try {
            BoundedResponseReader.read(ByteArrayInputStream(ByteArray(1025)), 1024L)
            fail("Expected updater metadata size limit to be enforced")
        } catch (_: IllegalArgumentException) {
            // Expected: actual streamed bytes, not Content-Length, are authoritative.
        }
    }

    @Test
    fun boundedReaderMakesProgressWhenBulkReadReturnsZero() {
        val input = object : ByteArrayInputStream("ok".toByteArray()) {
            private var first = true
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (first) {
                    first = false
                    return 0
                }
                return super.read(buffer, offset, length)
            }
        }
        assertEquals("ok", BoundedResponseReader.read(input))
    }
}
