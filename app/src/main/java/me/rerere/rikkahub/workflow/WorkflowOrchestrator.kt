package me.rerere.rikkahub.workflow

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.rikkahub.data.db.dao.WorkflowDAO
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalEntity
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalStatus
import me.rerere.rikkahub.data.db.entity.WorkflowDefinitionEntity
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepExecutionEntity
import java.security.MessageDigest
import java.util.UUID

interface WorkflowStepHandler {
    val type: String
    suspend fun execute(input: JsonObject): JsonObject
}
interface WorkflowStepHandlerRegistry { fun resolve(type: String): WorkflowStepHandler? }
class EmptyWorkflowStepHandlerRegistry : WorkflowStepHandlerRegistry {
    override fun resolve(type: String): WorkflowStepHandler? = null
}

data class WorkflowApprovalDecision(val approved: Boolean, val actor: String, val payloadJson: String? = null)
interface WorkflowApprovalDecisionProvider {
    suspend fun awaitDecision(approvalId: String, runId: String, stepKey: String): WorkflowApprovalDecision?
}
class PendingWorkflowApprovalDecisionProvider : WorkflowApprovalDecisionProvider {
    override suspend fun awaitDecision(approvalId: String, runId: String, stepKey: String) = null
}
enum class WorkflowApprovalResult { APPROVED, REJECTED, PENDING }

class WorkflowApprovalGate(
    private val dao: WorkflowDAO,
    private val decisionProvider: WorkflowApprovalDecisionProvider,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun authorize(runId: String, step: WorkflowStepExecutionEntity, attempt: WorkflowStepAttemptEntity, inputJson: String): WorkflowApprovalResult {
        val approvalId = newId()
        val digest = MessageDigest.getInstance("SHA-256").digest(inputJson.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        dao.insertApproval(WorkflowApprovalEntity(
            id = approvalId, runId = runId, stepExecutionId = step.id, attemptId = attempt.id,
            parameterDigest = digest, status = WorkflowApprovalStatus.PENDING, requestedAt = now(),
            decidedAt = null, decidedBy = null, decisionPayload = null,
        ))
        val decision = decisionProvider.awaitDecision(approvalId, runId, step.stepKey)
            ?: return WorkflowApprovalResult.PENDING
        val status = if (decision.approved) WorkflowApprovalStatus.APPROVED else WorkflowApprovalStatus.REJECTED
        if (!dao.decideApproval(approvalId, digest, status, now(), decision.actor, decision.payloadJson)) {
            return WorkflowApprovalResult.PENDING
        }
        return if (decision.approved) WorkflowApprovalResult.APPROVED else WorkflowApprovalResult.REJECTED
    }
}

class WorkflowOrchestrator(
    private val dao: WorkflowDAO,
    private val handlers: WorkflowStepHandlerRegistry,
    private val approvalGate: WorkflowApprovalGate,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun execute(goal: String, plan: WorkflowPlan): String {
        require(goal.isNotBlank())
        WorkflowContractValidator.validatePlan(plan)
        val timestamp = now()
        val runId = newId()
        dao.insertDefinition(WorkflowDefinitionEntity(plan.id, plan.version, plan.name, plan.description, plan.snapshot(), timestamp))
        dao.insertRun(WorkflowRunEntity(runId, plan.id, plan.version, goal, "DRAFT", timestamp, timestamp))
        val steps = plan.steps.sortedBy { it.index }.map { spec ->
            WorkflowStepExecutionEntity(newId(), runId, spec.key, spec.index, "PENDING", spec.inputJson, null, null, timestamp, timestamp)
        }
        steps.forEach { dao.insertStep(it) }
        check(dao.transitionRunStatus(runId, "DRAFT", "PLANNED", now()))
        check(dao.transitionRunStatus(runId, "PLANNED", "RUNNING", now()))
        val outputs = linkedMapOf<String, JsonObject>()
        val specs = plan.steps.associateBy { it.key }
        for (step in steps) {
            val spec = specs.getValue(step.stepKey)
            if (spec.condition != null && !WorkflowContractValidator.conditionMatches(spec.condition, outputs)) {
                check(dao.transitionStepStatus(runId, step.id, "PENDING", "SKIPPED", now()))
                continue
            }
            val handler = handlers.resolve(spec.handlerType) ?: return fail(runId, step, null, "No handler registered: ${spec.handlerType}")
            val input = WorkflowContractValidator.parseObject(spec.inputJson, "Input for ${spec.key}")
            val attempt = WorkflowStepAttemptEntity(
                newId(), step.id, (dao.getAttempts(step.id).maxOfOrNull { it.attemptNumber } ?: 0) + 1,
                "PENDING", spec.inputJson, null, null, false, now(), null,
            )
            if (!dao.insertAttempt(attempt)) return fail(runId, step, null, "Attempt creation rejected")
            check(dao.transitionStepStatus(runId, step.id, "PENDING", "RUNNING", now(), attempt.id))
            if (spec.requiresApproval) {
                when (approvalGate.authorize(runId, step, attempt, spec.inputJson)) {
                    WorkflowApprovalResult.PENDING -> {
                        check(dao.transitionStepStatus(runId, step.id, "RUNNING", "WAITING_APPROVAL", now(), attempt.id))
                        check(dao.transitionRunStatus(runId, "RUNNING", "WAITING_APPROVAL", now()))
                        return runId
                    }
                    WorkflowApprovalResult.REJECTED -> {
                        dao.transitionAttemptStatus(runId, step.id, attempt.id, "PENDING", "CANCELLED", now(), finishedAt = now())
                        dao.transitionStepStatus(runId, step.id, "RUNNING", "CANCELLED", now(), attempt.id)
                        dao.transitionRunStatus(runId, "RUNNING", "CANCELLED", now())
                        return runId
                    }
                    WorkflowApprovalResult.APPROVED -> Unit
                }
            }
            check(dao.transitionAttemptStatus(runId, step.id, attempt.id, "PENDING", "RUNNING", now()))
            try {
                val output = handler.execute(input)
                WorkflowContractValidator.validateOutput(spec, output)
                val json = Json.encodeToString(JsonObject.serializer(), output)
                check(dao.transitionAttemptStatus(runId, step.id, attempt.id, "RUNNING", "SUCCEEDED", now(), outputJson = json, finishedAt = now()))
                check(dao.transitionStepStatus(runId, step.id, "RUNNING", "SUCCEEDED", now(), attempt.id, json))
                outputs[spec.key] = output
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                return fail(runId, step, attempt.id, error.message ?: "Step failed")
            }
        }
        check(dao.transitionRunStatus(runId, "RUNNING", "COMPLETED", now()))
        return runId
    }

    private suspend fun fail(runId: String, step: WorkflowStepExecutionEntity, attemptId: String?, reason: String): String {
        if (attemptId != null) dao.transitionAttemptStatus(runId, step.id, attemptId, "RUNNING", "FAILED", now(), error = reason, finishedAt = now())
        dao.transitionStepStatus(runId, step.id, "PENDING", "FAILED", now(), attemptId, reason)
        dao.transitionStepStatus(runId, step.id, "RUNNING", "FAILED", now(), attemptId, reason)
        dao.transitionRunStatus(runId, "RUNNING", "FAILED", now(), reason)
        return runId
    }
}

private fun WorkflowPlan.snapshot(): String {
    val items = steps.sortedBy { it.index }.map { step ->
        buildJsonObject {
            put("key", step.key); put("index", step.index); put("handlerType", step.handlerType)
            put("inputJson", step.inputJson); put("requiresApproval", step.requiresApproval)
            put("requiredOutputKeys", JsonArray(step.requiredOutputKeys.sorted().map(::JsonPrimitive)))
            step.condition?.let { c -> put("condition", buildJsonObject {
                put("sourceStepKey", c.sourceStepKey); put("field", c.field); put("expectedJson", c.expectedJson)
            }) }
        }
    }
    return Json.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("id", id); put("version", version); put("name", name); put("description", description)
        put("steps", JsonArray(items))
    })
}
