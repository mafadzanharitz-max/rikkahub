package me.rerere.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class DocumentReadLimitsTest {
    @Test
    fun boundedStreamAllowsContentWithinBudget() {
        val input = BudgetInputStream(ByteArrayInputStream(byteArrayOf(1, 2, 3)), DocumentReadBudget(3))
        assertEquals(3, input.readBytes().size)
    }

    @Test
    fun boundedStreamRejectsExpandedContentOverBudget() {
        val input = BudgetInputStream(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), DocumentReadBudget(3))
        assertThrows(IOException::class.java) { input.readBytes() }
    }

    @Test
    fun skipCannotBypassExpandedContentBudget() {
        val input = BudgetInputStream(
            ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)),
            DocumentReadBudget(3),
        )
        assertThrows(IOException::class.java) { input.skip(4) }
    }

    @Test
    fun fileSizeGuardRejectsEmptyAndOversizedDocuments() {
        assertThrows(IllegalArgumentException::class.java) { requireDocumentFileSize(0, 10) }
        assertThrows(IllegalArgumentException::class.java) { requireDocumentFileSize(11, 10) }
        requireDocumentFileSize(10, 10)
    }
}
