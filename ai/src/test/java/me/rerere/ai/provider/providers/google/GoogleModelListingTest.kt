package me.rerere.ai.provider.providers.google

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import me.rerere.ai.provider.ProviderSetting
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
    fun interactionsDiscoveryAllowsOnlyDocumentedModels() {
        assertEquals(true, "gemini-3.8-flash".supportsGoogleInteractions())
        assertEquals(true, "gemini-3.1-flash-lite".supportsGoogleInteractions())
        assertEquals(false, "gemini-2.5-flash".supportsGoogleInteractions())
        assertEquals(false, "gemini-embedding-001".supportsGoogleInteractions())
    }

    @Test
    fun interactionsDiscoveryFilteringIsLimitedToFirstPartyEndpoints() {
        val official = ProviderSetting.Google(useInteractionsApi = true)
        assertEquals(true, official.shouldFilterInteractionsModelDiscovery())

        val customGateway = ProviderSetting.Google(
            baseUrl = "https://gateway.example/v1beta",
            useInteractionsApi = true,
        )
        assertEquals(false, customGateway.shouldFilterInteractionsModelDiscovery())

        val generateContent = ProviderSetting.Google(useInteractionsApi = false)
        assertEquals(false, generateContent.shouldFilterInteractionsModelDiscovery())

        val vertexGlobal = ProviderSetting.Google(
            vertexAI = true,
            useServiceAccount = true,
            useInteractionsApi = true,
            location = "global",
        )
        assertEquals(true, vertexGlobal.shouldFilterInteractionsModelDiscovery())

        val vertexUnsupportedRegion = vertexGlobal.copy(location = "us-central1")
        assertEquals(false, vertexUnsupportedRegion.shouldFilterInteractionsModelDiscovery())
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
