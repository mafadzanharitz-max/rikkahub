package me.rerere.rikkahub.data.repository

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KnowledgeEmbeddingMathTest {
    @Test
    fun `NVIDIA Nemotron 3.5 embedding uses operation specific input type only on official endpoint`() {
        assertEquals("passage", nvidiaNemotronInputType(
            "https://integrate.api.nvidia.com/v1", "nvidia/nemotron-3.5-embed-1b", "passage"
        ))
        assertEquals("query", nvidiaNemotronInputType(
            "https://integrate.api.nvidia.com/v1", "nvidia/nemotron-3.5-embed-1b", "query"
        ))
        assertNull(nvidiaNemotronInputType(
            "https://api.openai.com/v1", "text-embedding-3-small", "passage"
        ))
        assertNull(nvidiaNemotronInputType(
            "https://proxy.example/v1", "nvidia/nemotron-3.5-embed-1b", "passage"
        ))
    }

    @Test
    fun `float vectors round trip as little endian bytes`() {
        val values = listOf(0.25f, -1.5f, 3.0f)
        val decoded = decodeKnowledgeEmbedding(encodeKnowledgeEmbedding(values))
        assertArrayEquals(values.toFloatArray(), decoded!!, 0.000001f)
    }

    @Test
    fun `cosine similarity ranks aligned vectors above orthogonal vectors`() {
        val aligned = cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(2f, 0f))
        val orthogonal = cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))
        assertEquals(1f, aligned!!, 0.000001f)
        assertEquals(0f, orthogonal!!, 0.000001f)
    }

    @Test
    fun `invalid dimensions and zero vectors are rejected`() {
        assertNull(decodeKnowledgeEmbedding(byteArrayOf(1, 2, 3)))
        assertNull(cosineSimilarity(floatArrayOf(1f), floatArrayOf(1f, 2f)))
        assertNull(cosineSimilarity(floatArrayOf(0f), floatArrayOf(1f)))
    }
}
