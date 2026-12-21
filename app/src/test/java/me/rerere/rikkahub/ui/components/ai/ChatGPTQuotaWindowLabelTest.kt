package me.rerere.rikkahub.ui.components.ai

import me.rerere.rikkahub.R
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatGPTQuotaWindowLabelTest {
    @Test
    fun mapsFiveHourWindowToFiveHourLimit() {
        assertEquals(
            UsageWindowLabel(R.string.setting_provider_page_usage_limit_hours, 5),
            usageWindowLabel(300),
        )
    }

    @Test
    fun mapsWeeklyWindowToWeeklyLimit() {
        assertEquals(
            UsageWindowLabel(R.string.setting_provider_page_usage_limit_weekly),
            usageWindowLabel(10080),
        )
    }
}
