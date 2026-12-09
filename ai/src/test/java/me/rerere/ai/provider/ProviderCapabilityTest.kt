package me.rerere.ai.provider

import me.rerere.ai.provider.providers.chatgpt.ChatGPTProvider
import me.rerere.ai.provider.providers.claude.ClaudeProvider
import me.rerere.ai.provider.providers.google.GoogleProvider
import me.rerere.ai.provider.providers.grok.GrokProvider
import me.rerere.ai.provider.providers.openai.OpenAIProvider
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderCapabilityTest {
    private val client = OkHttpClient()
    private val credentials = AccountCredentialProvider { _, _ ->
        error("Capability inspection must not request account credentials")
    }

    @Test
    fun `built in providers declare only implemented request operations`() {
        val textOnly = setOf(ProviderCapability.TEXT_GENERATION)
        val openAi = setOf(
            ProviderCapability.TEXT_GENERATION,
            ProviderCapability.EMBEDDING_GENERATION,
            ProviderCapability.IMAGE_GENERATION,
            ProviderCapability.IMAGE_EDITING,
        )

        assertEquals(openAi, OpenAIProvider(client).capabilities)
        assertEquals(textOnly, GoogleProvider(client).capabilities)
        assertEquals(textOnly, ClaudeProvider(client).capabilities)
        assertEquals(textOnly, ChatGPTProvider(client, credentials).capabilities)
        assertEquals(textOnly, GrokProvider(client, credentials).capabilities)
    }
}
