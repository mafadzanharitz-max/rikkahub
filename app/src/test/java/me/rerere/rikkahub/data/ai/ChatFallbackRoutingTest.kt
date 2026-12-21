package me.rerere.rikkahub.data.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import me.rerere.ai.agent.AgentProviderCandidate
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelFallbackReference
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderHttpException
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.TextGenerationResult
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.ui.UIMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import kotlin.uuid.Uuid

class ChatFallbackRoutingTest {
    @Test
    fun `fallback candidates preserve resolver order and are wrapped with their own setting and model`() {
        val primaryModel = Model(modelId = "primary")
        val primarySetting = ProviderSetting.OpenAI(models = listOf(primaryModel))
        val firstModel = Model(modelId = "first-fallback")
        val firstSetting = ProviderSetting.Google(models = listOf(firstModel))
        val secondModel = Model(modelId = "second-fallback")
        val secondSetting = ProviderSetting.Claude(models = listOf(secondModel))
        val providers = listOf(primarySetting, firstSetting, secondSetting)
        val configuredPrimary = primaryModel.copy(
            fallbackModels = listOf(
                ModelFallbackReference(firstSetting.id, firstModel.id),
                ModelFallbackReference(secondSetting.id, secondModel.id),
            ),
        )
        val firstProvider = EmptyProvider()
        val secondProvider = EmptyProvider()
        val wrapped = mutableListOf<Pair<Provider<ProviderSetting>, UsageTag>>()
        val usageTag = UsageTag(UsageSource.CHAT)
        val providerById = mapOf(firstSetting.id to firstProvider, secondSetting.id to secondProvider)

        val candidates = buildChatFallbackCandidates(
            primaryProviderId = primarySetting.id,
            primaryModel = configuredPrimary,
            providers = providers,
            usageTag = usageTag,
            resolveProvider = { providerById.getValue(it.id) },
            wrapProvider = { provider, tag -> wrapped += provider to tag; provider },
        )

        assertEquals(listOf(firstModel.id, secondModel.id), candidates.map { it.model.id })
        assertEquals(listOf(firstSetting.id, secondSetting.id), candidates.map { it.providerSetting.id })
        assertSame(firstProvider, candidates[0].provider)
        assertSame(secondProvider, candidates[1].provider)
        assertEquals(listOf(usageTag, usageTag), wrapped.map { it.second })
    }

    @Test
    fun `conversation metadata retries eligible provider failures in configured order`() = runTest {
        val primaryModel = Model(modelId = "primary")
        val primarySetting = ProviderSetting.OpenAI(models = listOf(primaryModel))
        val firstModel = Model(modelId = "first-fallback")
        val firstSetting = ProviderSetting.Google(models = listOf(firstModel))
        val secondModel = Model(modelId = "second-fallback")
        val secondSetting = ProviderSetting.Claude(models = listOf(secondModel))
        val attempts = mutableListOf<String>()

        val result = generateWithProviderFallback(
            listOf(primarySetting to primaryModel, firstSetting to firstModel, secondSetting to secondModel),
        ) { setting, model ->
            attempts += "${setting.id}:${model.modelId}"
            if (model == primaryModel || model == firstModel) throw ProviderHttpException(503)
            "generated"
        }

        assertEquals(
            listOf(
                "${primarySetting.id}:primary",
                "${firstSetting.id}:first-fallback",
                "${secondSetting.id}:second-fallback",
            ),
            attempts,
        )
        assertEquals("generated", result)
    }

    @Test
    fun `conversation metadata does not fallback for non eligible provider errors`() = runTest {
        val primaryModel = Model(modelId = "primary")
        val primarySetting = ProviderSetting.OpenAI(models = listOf(primaryModel))
        val fallbackModel = Model(modelId = "fallback")
        val fallbackSetting = ProviderSetting.Google(models = listOf(fallbackModel))
        val attempts = mutableListOf<String>()

        try {
            generateWithProviderFallback(
                listOf(primarySetting to primaryModel, fallbackSetting to fallbackModel),
            ) { setting, _ ->
                attempts += setting.id.toString()
                throw ProviderHttpException(401)
            }
            fail("Expected authentication failure")
        } catch (error: ProviderHttpException) {
            assertEquals(401, error.statusCode)
        }

        assertEquals(listOf(primarySetting.id.toString()), attempts)
    }

    @Test
    fun `buildStep selects the active fallback model instead of the failed primary model`() {
        val primary = Model(modelId = "primary")
        val fallback = Model(modelId = "fallback", inputModalities = emptyList())

        assertSame(fallback, activeStepModel(primary, fallback))
        assertSame(primary, activeStepModel(primary, null))
    }
}

private class EmptyProvider : Provider<ProviderSetting> {
    override suspend fun listModels(providerSetting: ProviderSetting): List<Model> = emptyList()

    override suspend fun generateText(
        providerSetting: ProviderSetting,
        messages: List<UIMessage>,
        params: TextGenerationParams,
    ) = TextGenerationResult(
        id = "unused",
        model = params.model.modelId,
        message = UIMessage.assistant(""),
    )

    override suspend fun streamText(
        providerSetting: ProviderSetting,
        messages: List<UIMessage>,
        params: TextGenerationParams,
    ): Flow<StreamChunk> = flow {}
}
