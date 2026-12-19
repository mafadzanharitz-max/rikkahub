package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.ui.context.LocalSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownCitationUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun renderedSearchCitationForwardsItsExactIdToTheClickCallback(): Unit {
        val clickedIds = mutableListOf<String>()
        composeRule.setContent {
            MaterialExpressiveTheme {
                CompositionLocalProvider(LocalSettings provides Settings()) {
                    MarkdownBlock(
                        content = "Evidence source [citation,example.test](abc123)",
                        onClickCitation = { clickedIds += it },
                    )
                }
            }
        }

        composeRule.onNodeWithText("example.test").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(listOf("abc123"), clickedIds)
        }
    }
}
