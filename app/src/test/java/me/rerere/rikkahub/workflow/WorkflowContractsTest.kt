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
    @Test(expected = IllegalArgumentException::class)
    fun rejectsForwardConditionDependency() {
        val first = WorkflowStepSpec(
            key = "first", index = 0, handlerType = "noop",
            condition = WorkflowCondition("later", "ready", "true"),
        )
        val later = WorkflowStepSpec("later", 1, "noop")
        WorkflowContractValidator.validatePlan(
            WorkflowPlan("forward", 1, "Forward dependency", steps = listOf(first, later))
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownConditionDependency() {
        val step = WorkflowStepSpec(
            key = "consumer", index = 1, handlerType = "noop",
            condition = WorkflowCondition("missing", "ready", "true"),
        )
        WorkflowContractValidator.validatePlan(
            WorkflowPlan("unknown", 1, "Unknown dependency", steps = listOf(step))
        )
    }

    @Test
    fun acceptsConditionDependencyOnEarlierStep() {
        val source = WorkflowStepSpec("source", 0, "noop")
        val consumer = WorkflowStepSpec(
            key = "consumer", index = 1, handlerType = "noop",
            condition = WorkflowCondition("source", "ready", "true"),
        )
        WorkflowContractValidator.validatePlan(
            WorkflowPlan("ordered", 1, "Ordered dependency", steps = listOf(consumer, source))
        )
    }

    @Test
    fun workflowPlanSnapshotRoundTripsApprovalCursorAndCondition() {
        val plan = WorkflowPlan(
            id = "resume", version = 2, name = "Resume",
            steps = listOf(
                WorkflowStepSpec("first", 0, "handler", """{"step":"first"}""", requiresApproval = true),
                WorkflowStepSpec(
                    "second", 1, "handler", """{"step":"second"}""",
                    requiredOutputKeys = setOf("result"),
                    condition = WorkflowCondition("first", "ok", "true"),
                ),
            ),
        )
        assertTrue(WorkflowPlanSnapshotCodec.decode(WorkflowPlanSnapshotCodec.encode(plan)) == plan)
    }
}
