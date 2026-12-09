package me.rerere.rikkahub.data.datastore

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageGenerationModelSelectionTest {
    @Test
    fun `returns configured image model`() {
        val model = Model(
            modelId = "gpt-image-1",
            displayName = "Image model",
            type = ModelType.IMAGE,
        )
        val settings = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            imageGenerationModelId = model.id,
        )

        assertEquals(model, settings.getImageGenerationModel())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects selected chat model`() {
        val model = Model(
            modelId = "gpt-4o",
            displayName = "Chat model",
            type = ModelType.CHAT,
        )
        val settings = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            imageGenerationModelId = model.id,
        )

        settings.getImageGenerationModel()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects selected embedding model`() {
        val model = Model(
            modelId = "text-embedding-3-small",
            displayName = "Embedding model",
            type = ModelType.EMBEDDING,
        )
        val settings = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            imageGenerationModelId = model.id,
        )

        settings.getImageGenerationModel()
    }

    @Test(expected = IllegalStateException::class)
    fun `rejects missing selected model`() {
        Settings(
            providers = emptyList(),
        ).getImageGenerationModel()
    }
}
