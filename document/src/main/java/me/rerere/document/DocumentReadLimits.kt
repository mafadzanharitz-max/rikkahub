package me.rerere.document

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

internal const val MAX_PDF_INPUT_BYTES = 16L * 1024 * 1024
internal const val MAX_ARCHIVE_INPUT_BYTES = 64L * 1024 * 1024
internal const val MAX_DOCUMENT_EXPANDED_BYTES = 16L * 1024 * 1024
internal const val MAX_DOCUMENT_ARCHIVE_ENTRIES = 2_000
internal const val MAX_PRESENTATION_SLIDES = 500
internal const val MAX_DOCUMENT_TEXT_CHARS = 2_000_000

internal fun requireDocumentFileSize(fileLength: Long, maximum: Long) {
    require(fileLength in 1..maximum) {
        "Document size must be between 1 and $maximum bytes"
    }
}

internal class DocumentReadBudget(private val maximumBytes: Long) {
    private var consumedBytes = 0L

    @Synchronized
    fun consume(byteCount: Int) {
        if (byteCount <= 0) return
        if (consumedBytes > maximumBytes - byteCount) {
            throw IOException("Document expanded content exceeds $maximumBytes bytes")
        }
        consumedBytes += byteCount
    }
}

internal class BudgetInputStream(
    input: InputStream,
    private val budget: DocumentReadBudget,
) : FilterInputStream(input) {
    override fun read(): Int {
        val value = super.read()
        if (value >= 0) budget.consume(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(buffer, offset, length)
        if (count > 0) budget.consume(count)
        return count
    }

    override fun skip(byteCount: Long): Long {
        if (byteCount <= 0) return 0
        val buffer = ByteArray(minOf(8_192L, byteCount).toInt())
        var skipped = 0L
        while (skipped < byteCount) {
            val count = read(buffer, 0, minOf(buffer.size.toLong(), byteCount - skipped).toInt())
            if (count < 0) break
            skipped += count
        }
        return skipped
    }
}
