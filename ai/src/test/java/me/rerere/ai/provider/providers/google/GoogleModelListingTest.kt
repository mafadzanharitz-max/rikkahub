package me.rerere.ai.provider.providers.google

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleModelListingTest {
    @Test
    fun embeddingOnlyModelsAreNotDiscoveredAsGoogleChatModels() {
        assertEquals(false, listOf("embedContent").supportsGoogleChatGeneration())
    }

    @Test
    fun chatModelsAreDiscovered() {
        assertEquals(true, listOf("generateContent").supportsGoogleChatGeneration())
    }

    @Test
    fun modelsSupportingChatAndEmbeddingRemainDiscoverableAsChatModels() {
        assertEquals(true, listOf("generateContent", "embedContent").supportsGoogleChatGeneration())
    }

    @Test
    fun missingSupportedMethodsSkipsModel() {
        val model = Json.parseToJsonElement("""{"name":"models/gemini-test"}""").jsonObject
        assertNull(model.supportedGenerationMethodsOrNull())
    }

    @Test
    fun malformedMethodsAreIgnoredWithoutCrashing() {
        val model = Json.parseToJsonElement("""{"supportedGenerationMethods":["generateContent",null,42,{}]}""").jsonObject
        assertEquals(listOf("generateContent"), model.supportedGenerationMethodsOrNull())
    }

    @Test
    fun missingDisplayNameFallsBackToModelId() {
        val model = Json.parseToJsonElement("""{"name":"models/gemini-test","displayName":""}""").jsonObject
        val id = model.googleModelIdOrNull()!!
        assertEquals("gemini-test", id)
        assertEquals(id, model.googleDisplayNameOrFallback(id))
    }

    @Test
    fun blankOrMissingModelNameIsRejected() {
        assertNull(Json.parseToJsonElement("""{"name":""}""").jsonObject.googleModelIdOrNull())
        assertNull(Json.parseToJsonElement("""{"displayName":"Model"}""").jsonObject.googleModelIdOrNull())
    }
}
