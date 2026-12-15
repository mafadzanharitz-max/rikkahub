package me.rerere.rikkahub.workflow

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowGoalPlannerTest {
    private val writeTool = Tool(
        name = "write",
        description = "Write one approved item",
        parameters = {
            InputSchema.Obj(
                properties = JsonObject(mapOf("text" to JsonPrimitive("string"))),
                required = listOf("text"),
            )
        },
        needsApproval = { true },
        execute = { listOf(UIMessagePart.Text("written")) },
    )

    @Test
    fun plannerCompilesGoalStepsAndDerivesApprovalFromToolPolicy() = runBlocking {
        val plan = parseWorkflowGoalPlan(
            goal = "Prepare and publish a note",
            generatedJson = """{"name":"Publish note","steps":[
                {"key":"draft","toolName":"write","arguments":{"text":"draft"}},
                {"key":"publish","toolName":"write","arguments":{"text":"final"},"dependsOn":["draft"]}
            ]}""",
            availableTools = listOf(writeTool),
            planId = "plan-1",
        )

        assertEquals("plan-1", plan.id)
        assertEquals(listOf("draft", "publish"), plan.steps.map { it.key })
        assertEquals(setOf("draft"), plan.steps[1].dependencies)
        assertTrue(plan.steps.all { it.requiresApproval })
        assertEquals("write", WorkflowContractValidator.parseObject(plan.steps[0].inputJson, "input")
            .getValue("toolName").toString().trim('"'))
    }

    @Test(expected = IllegalArgumentException::class)
    fun plannerRejectsUnavailableTool(): Unit = runBlocking {
        parseWorkflowGoalPlan(
            "Do work",
            """{"steps":[{"key":"one","toolName":"missing","arguments":{}}]}""",
            listOf(writeTool),
            "plan-2",
        )
        Unit
    }

    @Test(expected = IllegalArgumentException::class)
    fun plannerRejectsForwardDependency(): Unit = runBlocking {
        parseWorkflowGoalPlan(
            "Do work",
            """{"steps":[
                {"key":"first","toolName":"write","arguments":{"text":"a"},"dependsOn":["later"]},
                {"key":"later","toolName":"write","arguments":{"text":"b"}}
            ]}""",
            listOf(writeTool),
            "plan-3",
        )
        Unit
    }

    @Test(expected = IllegalArgumentException::class)
    fun plannerRejectsMissingRequiredToolArguments(): Unit = runBlocking {
        parseWorkflowGoalPlan(
            "Do work",
            """{"steps":[{"key":"one","toolName":"write","arguments":{}}]}""",
            listOf(writeTool),
            "plan-4",
        )
        Unit
    }
}
