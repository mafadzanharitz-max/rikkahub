package me.rerere.ai.provider

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class ModelFallbackTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `legacy model JSON decodes with an empty fallback list`() {
        val model = json.decodeFromString<Model>(
            """{"modelId":"legacy-model","displayName":"Legacy"}"""
        )

        assertTrue(model.fallbackModels.isEmpty())
    }

    @Test
    fun `fallback references survive model serialization round trip`() {
        val providerId = Uuid.random()
        val fallbackModelId = Uuid.random()
        val model = Model(
            modelId = "primary",
            fallbackModels = listOf(ModelFallbackReference(providerId, fallbackModelId)),
        )

        val decoded = json.decodeFromString<Model>(json.encodeToString(model))

        assertEquals(model.fallbackModels, decoded.fallbackModels)
    }

    @Test
    fun `resolver preserves order and limits the chain to three valid candidates`() {
        val providers = (1..4).map { index ->
            ProviderSetting.OpenAI(
                id = Uuid.random(),
                name = "provider-$index",
                models = listOf(Model(modelId = "model-$index")),
            )
        }
        val primaryProviderId = Uuid.random()
        val primary = Model(
            fallbackModels = providers.map { provider ->
                ModelFallbackReference(provider.id, provider.models.single().id)
            },
        )

        val resolved = resolveModelFallbacks(primaryProviderId, primary, providers)

        assertEquals(3, resolved.size)
        assertEquals(providers.take(3).map { it.id }, resolved.map { it.providerSetting.id })
    }

    @Test
    fun `resolver removes duplicates primary inactive providers and missing models`() {
        val primaryProvider = ProviderSetting.OpenAI(models = listOf(Model(modelId = "primary")))
        val active = ProviderSetting.OpenAI(models = listOf(Model(modelId = "available")))
        val inactive = ProviderSetting.OpenAI(enabled = false, models = listOf(Model(modelId = "disabled")))
        val primaryModel = primaryProvider.models.single()
        val activeModel = active.models.single()
        val missingModelId = Uuid.random()
        val primary = primaryModel.copy(
            fallbackModels = listOf(
                ModelFallbackReference(primaryProvider.id, primaryModel.id),
                ModelFallbackReference(active.id, activeModel.id),
                ModelFallbackReference(active.id, activeModel.id),
                ModelFallbackReference(inactive.id, inactive.models.single().id),
                ModelFallbackReference(active.id, missingModelId),
            ),
        )

        val resolved = resolveModelFallbacks(primaryProvider.id, primary, listOf(primaryProvider, active, inactive))

        assertEquals(1, resolved.size)
        assertEquals(active.id, resolved.single().providerSetting.id)
        assertEquals(activeModel.id, resolved.single().model.id)
    }
}
