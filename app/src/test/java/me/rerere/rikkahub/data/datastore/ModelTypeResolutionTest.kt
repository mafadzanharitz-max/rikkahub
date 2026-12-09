package me.rerere.rikkahub.data.datastore

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTypeResolutionTest {
    @Test
    fun `typed lookup returns model of expected type`() {
        val model = Model(modelId = "gpt-4o", displayName = "Chat", type = ModelType.CHAT)
        val settings = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
        )

        assertEquals(model, settings.findModelById(model.id, ModelType.CHAT))
    }

    @Test
    fun `typed lookup rejects model whose type changed`() {
        val model = Model(modelId = "gpt-4o", displayName = "Former chat", type = ModelType.IMAGE)
        val settings = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
        )

        assertNull(settings.findModelById(model.id, ModelType.CHAT))
    }
}
