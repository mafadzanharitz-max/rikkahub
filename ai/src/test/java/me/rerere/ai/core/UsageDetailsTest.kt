package me.rerere.ai.core

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageDetailsTest {
    @Test
    fun `usage details include prompt completion reasoning cached and calculated total`(): Unit {
        val details = TokenUsage(promptTokens = 120, completionTokens = 30, reasoningTokens = 12, cachedTokens = 40).toUsageDetails()
        assertEquals(120, details.promptTokens)
        assertEquals(30, details.completionTokens)
        assertEquals(12, details.reasoningTokens)
        assertEquals(40, details.cachedTokens)
        assertEquals(150, details.totalTokens)
    }

    @Test
    fun `usage sum accumulates reasoning tokens`(): Unit {
        val total = TokenUsage(promptTokens = 10, reasoningTokens = 2).sum(TokenUsage(promptTokens = 20, reasoningTokens = 3))
        assertEquals(5, total?.reasoningTokens)
    }
}
