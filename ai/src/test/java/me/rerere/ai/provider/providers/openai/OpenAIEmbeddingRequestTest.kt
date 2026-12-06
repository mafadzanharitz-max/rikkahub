package me.rerere.ai.provider.providers.openai

import me.rerere.ai.provider.EmbeddingGenerationParams
import me.rerere.ai.provider.Model
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlinx.serialization.json.jsonPrimitive

class OpenAIEmbeddingRequestTest {
    @Test
    fun `embedding request includes passage input type when provided`() {
        val body = buildEmbeddingRequestBody(
            EmbeddingGenerationParams(
                model = Model(modelId = "nvidia/nemotron-3.5-embed-1b"),
                input = listOf("document text"),
                inputType = "passage",
            )
        )

        assertEquals("passage", body["input_type"]?.jsonPrimitive?.content)
    }

    @Test
    fun `embedding request includes query input type when provided`() {
        val body = buildEmbeddingRequestBody(
            EmbeddingGenerationParams(
                model = Model(modelId = "nvidia/nemotron-3.5-embed-1b"),
                input = listOf("search text"),
                inputType = "query",
            )
        )

        assertEquals("query", body["input_type"]?.jsonPrimitive?.content)
    }

    @Test
    fun `embedding request omits input type for generic OpenAI compatible providers`() {
        val body = buildEmbeddingRequestBody(
            EmbeddingGenerationParams(
                model = Model(modelId = "text-embedding-3-small"),
                input = listOf("text"),
            )
        )

        assertNull(body["input_type"])
    }
}
