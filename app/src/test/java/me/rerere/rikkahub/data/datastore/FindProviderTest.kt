package me.rerere.rikkahub.data.datastore

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.uuid.Uuid

class FindProviderTest {
    @Test
    fun `findProvider returns base provider when model has no overwrite`() {
        val model = Model(modelId = "gpt-image-2", displayName = "gpt-image-2", type = ModelType.IMAGE)
        val provider = ProviderSetting.OpenAI(
            name = "OpenAI",
            models = listOf(model),
        )

        val resolved = model.findProvider(listOf(provider))

        assertEquals(provider.id, resolved?.id)
        assertEquals("OpenAI", resolved?.name)
    }

    @Test
    fun `findProvider returns overwrite instead of looking it up in settings providers`() {
        val overwrite = ProviderSetting.OpenAI(
            name = "Override",
            apiKey = "override-key",
            baseUrl = "https://override.example/v1",
        )
        val model = Model(
            modelId = "gpt-image-2",
            displayName = "gpt-image-2",
            type = ModelType.IMAGE,
            providerOverwrite = overwrite,
        )
        val provider = ProviderSetting.OpenAI(
            name = "OpenAI",
            apiKey = "base-key",
            models = listOf(model),
        )
        val providers = listOf(provider)

        val resolved = model.findProvider(providers)

        assertNotNull(resolved)
        assertEquals(overwrite.id, resolved?.id)
        assertEquals("Override", resolved?.name)
        assertEquals("https://override.example/v1", (resolved as ProviderSetting.OpenAI).baseUrl)
        assertEquals("override-key", resolved.apiKey)
        assertNotEquals(provider.id, resolved.id)
        assertNull(providers.find { it.id == resolved.id })
    }
    @Test
    fun `findProvider rejects a disabled owning provider even when override is enabled`() {
        val model = Model(modelId = "gpt-4o", displayName = "GPT-4o")
        val provider = ProviderSetting.OpenAI(
            name = "Disabled",
            enabled = false,
            models = listOf(model),
        )
        val override = ProviderSetting.OpenAI(
            name = "Override",
            enabled = true,
            apiKey = "override-key",
        )
        val modelWithOverride = model.copy(providerOverwrite = override)

        assertNull(modelWithOverride.findProvider(listOf(provider)))
    }

    @Test
    fun `findProvider falls back to owning provider when override is disabled`() {
        val model = Model(modelId = "gpt-4o", displayName = "GPT-4o")
        val provider = ProviderSetting.OpenAI(
            name = "Primary",
            models = listOf(model),
        )
        val disabledOverride = ProviderSetting.OpenAI(
            name = "Disabled override",
            enabled = false,
            apiKey = "override-key",
        )

        val resolved = model.copy(providerOverwrite = disabledOverride)
            .findProvider(listOf(provider))

        assertEquals(provider.id, resolved?.id)
        assertEquals("Primary", resolved?.name)
    }

    @Test
    fun `findProvider ignores override when requested but still respects owning provider enabled state`() {
        val model = Model(modelId = "gpt-4o", displayName = "GPT-4o")
        val provider = ProviderSetting.OpenAI(
            name = "Primary",
            models = listOf(model),
        )
        val override = ProviderSetting.OpenAI(name = "Override", apiKey = "override-key")

        val resolved = model.copy(providerOverwrite = override)
            .findProvider(listOf(provider), checkOverwrite = false)

        assertEquals(provider.id, resolved?.id)
        assertEquals("Primary", resolved?.name)
    }

}
