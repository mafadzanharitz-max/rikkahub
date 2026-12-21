package me.rerere.ai.provider.providers.google

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleUsageParsingTest {
    @Test
    fun `Gemini thoughtsTokenCount maps to reasoning usage`() {
        val usage = GoogleProvider(OkHttpClient()).parseUsageMeta(
            Json.parseToJsonElement(
                """{"promptTokenCount":10,"candidatesTokenCount":20,"thoughtsTokenCount":8,"totalTokenCount":38}"""
            ).jsonObject
        )
        assertEquals(8, usage?.reasoningTokens)
    }
}
