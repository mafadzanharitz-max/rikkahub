package me.rerere.rikkahub.workflow

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Regression coverage for exact JSON branch-condition evaluation.
class WorkflowContractsTest {
    @Test fun branchConditionMatchesOnlyExactJsonValue() {
        val condition = WorkflowCondition("inspect", "safe", "true")
        assertTrue(
            WorkflowContractValidator.conditionMatches(
                condition,
                mapOf("inspect" to JsonObject(mapOf("safe" to JsonPrimitive(true)))),
            ),
        )
        assertFalse(
            WorkflowContractValidator.conditionMatches(
                condition,
                mapOf("inspect" to JsonObject(mapOf("safe" to JsonPrimitive(false)))),
            ),
        )
    }

    @Test fun requiredOutputFieldsAreEnforced() {
        val step = WorkflowStepSpec("publish", 0, "publisher", requiredOutputKeys = setOf("url", "revision"))
        try {
            WorkflowContractValidator.validateOutput(step, JsonObject(mapOf("url" to JsonPrimitive("https://example.test"))))
            throw AssertionError("Missing required output must fail")
        } catch (_: IllegalArgumentException) {
            assertTrue(true)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonObjectInput() {
        WorkflowContractValidator.parseObject("""["invalid"]""", "input")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateStepKeys() {
        val step = WorkflowStepSpec("duplicate", 0, "noop")
        WorkflowContractValidator.validatePlan(WorkflowPlan("test", 1, "Test", steps = listOf(step, step.copy(index = 1))))
    }
}
