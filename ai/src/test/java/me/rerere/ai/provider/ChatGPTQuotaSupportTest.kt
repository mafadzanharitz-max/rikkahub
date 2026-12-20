package me.rerere.ai.provider

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGPTQuotaSupportTest {
    @Test
    fun chatGptQuotaRequiresAnAccountCredential() {
        assertFalse(ProviderSetting.ChatGPT().supportsQuota)
        assertTrue(
            ProviderSetting.ChatGPT(
                credential = OAuthCredential(accessToken = "chatgpt-access-token"),
            ).supportsQuota
        )
    }

    @Test
    fun grokAndApiKeyQuotaBehaviorRemainsUnchanged() {
        assertFalse(ProviderSetting.Grok().supportsQuota)
        assertTrue(
            ProviderSetting.Grok(
                credential = OAuthCredential(accessToken = "grok-access-token"),
            ).supportsQuota
        )
        assertFalse(ProviderSetting.OpenAI().supportsQuota)
        assertTrue(
            ProviderSetting.OpenAI(
                quotaQuery = QuotaQuery(enabled = true),
            ).supportsQuota
        )
    }
}
