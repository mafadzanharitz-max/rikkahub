package me.rerere.rikkahub.ui.pages.workflow

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.db.entity.WorkflowEventEntity
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepExecutionEntity
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.Navigator
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkflowHistoryPageTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun selectingRunShowsItsStepsAndAppendOnlyEventHistory(): Unit {
        val run = WorkflowRunEntity(
            id = "run-ui", workflowId = "workflow-ui", definitionVersion = 1,
            goal = "Prepare release notes", status = "COMPLETED", createdAt = 100, updatedAt = 200,
        )
        val entry = WorkflowRunHistoryEntry(
            run = run,
            steps = listOf(
                WorkflowStepExecutionEntity(
                    id = "step-ui", runId = run.id, stepKey = "publish", stepIndex = 0,
                    status = "SUCCEEDED", inputJson = "{}", outputJson = """{"published":true}""",
                    error = null, createdAt = 100, updatedAt = 200,
                ),
            ),
            attemptsByStep = emptyMap(),
            events = listOf(
                WorkflowEventEntity(
                    id = 1, runId = run.id, stepExecutionId = null, attemptId = null,
                    eventType = "RUN_STATUS_CHANGED", fromStatus = "RUNNING", toStatus = "COMPLETED",
                    payloadJson = null, createdAt = 200,
                ),
            ),
        )
        var selected by mutableStateOf<WorkflowRunHistoryEntry?>(null)
        composeRule.setContent {
            MaterialExpressiveTheme {
                CompositionLocalProvider(
                    LocalNavController provides Navigator(mutableListOf<NavKey>(Screen.Chat("workflow-history-test")))
                ) {
                    WorkflowHistoryContent(
                    runs = listOf(run),
                    selectedRun = selected,
                    onSelectRun = { selected = entry },
                    onClearSelection = { selected = null },
                    onRefresh = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("Prepare release notes").performClick()
        composeRule.onNodeWithText("Steps").assertExists()
        composeRule.onNodeWithText("1. publish").assertExists()
        composeRule.onNodeWithText("Event history").assertExists()
        composeRule.onNodeWithText("RUNNING → COMPLETED", substring = true).assertExists()
    }
}
