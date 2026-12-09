package me.rerere.rikkahub.ui.components.ai

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelListStateTest {
    @Test
    fun `current model is visible when its type matches selector`() {
        val model = Model(modelId = "gpt-image-1", displayName = "Image", type = ModelType.IMAGE)
        val state = ModelListState(
            modelId = model.id,
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            type = ModelType.IMAGE,
        )

        assertEquals(model, state.currentModel)
    }

    @Test
    fun `current model is hidden when its type no longer matches selector`() {
        val model = Model(modelId = "gpt-image-1", displayName = "Changed to chat", type = ModelType.CHAT)
        val state = ModelListState(
            modelId = model.id,
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            type = ModelType.IMAGE,
        )

        assertNull(state.currentModel)
    }
}
