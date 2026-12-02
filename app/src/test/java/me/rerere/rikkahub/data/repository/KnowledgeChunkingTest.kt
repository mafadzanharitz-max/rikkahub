package me.rerere.rikkahub.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeChunkingTest {
    @Test
    fun chunksKeepValidSourceRangesAndStableOrdinals() {
        val source = (1..80).joinToString("\n\n") { index ->
            "Section $index: " + "knowledge ".repeat(24)
        }

        val chunks = chunkKnowledgeText("source-1", source)

        assertTrue(chunks.size > 1)
        chunks.forEachIndexed { index, chunk ->
            assertEquals(index, chunk.ordinal)
            assertEquals(chunk.content, source.substring(chunk.charStart, chunk.charEnd))
            assertTrue(chunk.content.length <= 1_200)
            assertTrue(chunk.content.isNotBlank())
        }
    }

    @Test
    fun chunksRetainOverlapAcrossBoundaries() {
        val source = "alpha ".repeat(500)
        val chunks = chunkKnowledgeText("source-2", source)

        assertTrue(chunks.size > 1)
        assertTrue(chunks.zipWithNext().all { (first, second) ->
            second.charStart < first.charEnd
        })
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankDocumentsAreRejected() {
        chunkKnowledgeText("source-3", "  \n\n ")
    }
}
