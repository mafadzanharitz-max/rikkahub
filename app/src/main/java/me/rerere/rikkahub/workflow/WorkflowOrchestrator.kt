package me.rerere.rikkahub.workflow

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.tools.ChatToolFactory
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import kotlin.uuid.Uuid
import me.rerere.rikkahub.data.db.dao.WorkflowDAO
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalEntity
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalStatus
import me.rerere.rikkahub.data.db.entity.WorkflowDefinitionEntity
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepExecutionEntity
import java.security.MessageDigest
import java.util.UUID

data class WorkflowExecutionContext(
    val settings: Settings, val assistant: Assistant, val model: Model,
    val conversationId: Uuid, val workspaceCwd: String? = null,
)
interface WorkflowStepHandler {
    val type: String
    suspend fun execute(input: JsonObject): JsonObject = error("Legacy workflow handler is not implemented")
    suspend fun execute(input: JsonObject, attemptId: String, approvalDigest: String): JsonObject = execute(input)
}
interface WorkflowStepHandlerRegistry { fun resolve(type: String): WorkflowStepHandler? }
fun interface WorkflowStepHandlerRegistryFactory {
    suspend fun create(context: WorkflowExecutionContext?): WorkflowStepHandlerRegistry
}

object WorkflowToolOutputAdapter {
    fun toStructuredOutput(parts: List<UIMessagePart>): JsonObject = buildJsonObject {
        put("parts", JsonArray(parts.map(::encodePart)))
        put("text", JsonPrimitive(parts.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }))
    }
    private fun encodePart(part: UIMessagePart): JsonObject = when (part) {
        is UIMessagePart.Text -> buildJsonObject { put("type", "text"); put("text", part.text) }
        is UIMessagePart.Image -> buildJsonObject { put("type", "image"); put("url", part.url) }
        is UIMessagePart.Video -> buildJsonObject { put("type", "video"); put("url", part.url); put("mime", part.mime) }
        is UIMessagePart.Audio -> buildJsonObject { put("type", "audio"); put("url", part.url); put("mime", part.mime) }
        is UIMessagePart.Document -> buildJsonObject { put("type", "document"); put("url", part.url); put("fileName", part.fileName); put("mime", part.mime) }
        is UIMessagePart.Reasoning -> buildJsonObject { put("type", "reasoning"); put("text", part.reasoning); put("kind", part.reasoningType.name) }
        UIMessagePart.Search -> buildJsonObject { put("type", "search") }
        is UIMessagePart.ToolCall -> buildJsonObject { put("type", "tool_call"); put("id", part.toolCallId); put("name", part.toolName); put("arguments", part.arguments) }
        is UIMessagePart.ToolResult -> buildJsonObject { put("type", "tool_result"); put("id", part.toolCallId); put("name", part.toolName); put("content", part.content); put("arguments", part.arguments) }
        is UIMessagePart.ServerTool -> buildJsonObject { put("type", "server_tool"); put("id", part.toolCallId); put("name", part.toolName); part.input?.let { put("input", it) }; part.output?.let { put("output", it) }; put("status", part.status.name) }
        is UIMessagePart.Tool -> buildJsonObject { put("type", "tool"); put("id", part.toolCallId); put("name", part.toolName); put("input", part.input); put("output", JsonArray(part.output.map(::encodePart))) }
        is UIMessagePart.Notice -> buildJsonObject { put("type", "notice"); put("title", part.title); put("text", part.text) }
    }
}
internal fun workflowParameterDigest(inputJson: String): String =
    MessageDigest.getInstance("SHA-256").digest(inputJson.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

internal suspend fun executeWorkflowToolWithApproval(
    tool: me.rerere.ai.core.Tool, arguments: JsonElement, attemptId: String, approvalDigest: String,
    isAuthorized: suspend (String, String) -> Boolean,
): List<UIMessagePart> {
    if (!tool.needsApproval(arguments)) return tool.execute(arguments)
    check(isAuthorized(attemptId, approvalDigest)) { "Tool approval is not authorized for this workflow attempt" }
    val approvedExecution = tool.executeWithApproval ?: error("Approval-aware tool execution path is missing")
    return approvedExecution(arguments, true)
}

class ScopedR5WorkflowStepHandlerRegistry private constructor(private val handlers: Map<String, WorkflowStepHandler>) : WorkflowStepHandlerRegistry {
    override fun resolve(type: String): WorkflowStepHandler? = handlers[type]
    companion object {
        suspend fun create(context: WorkflowExecutionContext, chatToolFactory: ChatToolFactory, dao: WorkflowDAO): ScopedR5WorkflowStepHandlerRegistry {
            val tools = chatToolFactory.createTools(context.settings, context.assistant, context.model, context.conversationId, context.workspaceCwd)
            return fromTools(tools, dao)
        }

        internal fun fromTools(tools: List<Tool>, dao: WorkflowDAO): ScopedR5WorkflowStepHandlerRegistry {
            require(tools.map { it.name }.distinct().size == tools.size) {
                "R5 execution tool names must be unique"
            }
            return ScopedR5WorkflowStepHandlerRegistry(tools.associate { tool ->
                tool.name to object : WorkflowStepHandler {
                    override val type = tool.name
                    override suspend fun execute(input: JsonObject, attemptId: String, approvalDigest: String): JsonObject {
                        require(input["toolName"]?.let { (it as? JsonPrimitive)?.content } == tool.name) { "R5 input toolName mismatch" }
                        val arguments = input["arguments"] ?: JsonObject(emptyMap())
                        val parts = executeWorkflowToolWithApproval(tool, arguments, attemptId, approvalDigest, dao::isAttemptApprovalAuthorized)
                        return WorkflowToolOutputAdapter.toStructuredOutput(parts)
                    }
                }
            }.toMap())
        }
    }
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
    private val handlers: WorkflowStepHandlerRegistryFactory,
    private val approvalGate: WorkflowApprovalGate,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    constructor(
        dao: WorkflowDAO,
        handlers: WorkflowStepHandlerRegistry,
        approvalGate: WorkflowApprovalGate,
        now: () -> Long = System::currentTimeMillis,
        newId: () -> String = { UUID.randomUUID().toString() },
    ) : this(dao, WorkflowStepHandlerRegistryFactory { handlers }, approvalGate, now, newId)

    suspend fun execute(context: WorkflowExecutionContext, goal: String, plan: WorkflowPlan): String {
        require(goal.isNotBlank())
        WorkflowContractValidator.validatePlan(plan)
        val timestamp = now()
        val runId = newId()
        dao.insertDefinition(WorkflowDefinitionEntity(
            plan.id, plan.version, plan.name, plan.description,
            WorkflowPlanSnapshotCodec.encode(plan), timestamp,
        ))
        dao.insertRun(WorkflowRunEntity(runId, plan.id, plan.version, goal, "DRAFT", timestamp, timestamp))
        val steps = plan.steps.sortedBy { it.index }.map { spec ->
            WorkflowStepExecutionEntity(
                newId(), runId, spec.key, spec.index, "PENDING",
                spec.inputJson, null, null, timestamp, timestamp,
            )
        }
        steps.forEach { dao.insertStep(it) }
        check(dao.transitionRunStatus(runId, "DRAFT", "PLANNED", now()))
        check(dao.transitionRunStatus(runId, "PLANNED", "RUNNING", now()))
        return executeFrom(runId, plan, steps, linkedMapOf(), steps.first().stepIndex, handlers.create(context))
    }

    suspend fun cancel(runId: String): Boolean = dao.cancelRun(runId, now())

    /** Compatibility entry point for tests and callers with an already-scoped registry. */
    suspend fun resumeAfterApproval(
        approvalId: String,
        expectedDigest: String,
        decision: WorkflowApprovalDecision,
    ): String? = resumeAfterApprovalInternal(null, approvalId, expectedDigest, decision)

    /** Consume one pending approval atomically, then resume the immutable plan at its exact cursor. */
    suspend fun resumeAfterApproval(
        context: WorkflowExecutionContext,
        approvalId: String,
        expectedDigest: String,
        decision: WorkflowApprovalDecision,
    ): String? = resumeAfterApprovalInternal(context, approvalId, expectedDigest, decision)

    private suspend fun resumeAfterApprovalInternal(
        context: WorkflowExecutionContext?,
        approvalId: String,
        expectedDigest: String,
        decision: WorkflowApprovalDecision,
    ): String? {
        val approval = dao.getApproval(approvalId) ?: return null
        val run = dao.getRun(approval.runId) ?: return null
        if (run.status != "WAITING_APPROVAL") return null
        val definition = dao.getDefinition(run.workflowId, run.definitionVersion) ?: return null
        val plan = runCatching { WorkflowPlanSnapshotCodec.decode(definition.definitionJson) }.getOrNull()
            ?: return null
        val steps = dao.getSteps(run.id)
        val cursor = steps.singleOrNull { it.id == approval.stepExecutionId } ?: return null
        val attempt = dao.getAttempts(cursor.id).singleOrNull { it.id == approval.attemptId } ?: return null
        val spec = plan.steps.singleOrNull { it.key == cursor.stepKey } ?: return null
        val orderedSpecs = plan.steps.sortedBy { it.index }
        val orderedSteps = steps.sortedBy { it.stepIndex }
        if (plan.id != run.workflowId || plan.version != run.definitionVersion ||
            orderedSteps.size != orderedSpecs.size ||
            orderedSteps.zip(orderedSpecs).any { (stored, spec) ->
                stored.stepKey != spec.key || stored.stepIndex != spec.index || stored.inputJson != spec.inputJson
            }
        ) return null
        if (!spec.requiresApproval || spec.index != cursor.stepIndex ||
            cursor.status != "WAITING_APPROVAL" || cursor.inputJson != spec.inputJson ||
            attempt.inputJson != spec.inputJson ||
            attempt.status !in setOf("PENDING", "WAITING_APPROVAL") ||
            attempt.outcomeUnknown || approval.runId != run.id ||
            approval.stepExecutionId != cursor.id || approval.attemptId != attempt.id ||
            approval.status != WorkflowApprovalStatus.PENDING
        ) return null

        val precedingSteps = steps.filter { it.stepIndex < cursor.stepIndex }
        if (precedingSteps.any { it.status !in setOf("SUCCEEDED", "SKIPPED") }) return null
        if (steps.any { it.stepIndex > cursor.stepIndex && it.status != "PENDING" }) return null
        val outputs = linkedMapOf<String, JsonObject>()
        for (completed in precedingSteps.filter { it.status == "SUCCEEDED" }) {
            val successfulAttempt = dao.getAttempts(completed.id).lastOrNull { it.status == "SUCCEEDED" }
                ?: return null
            val outputJson = successfulAttempt.outputJson ?: return null
            outputs[completed.stepKey] = runCatching {
                WorkflowContractValidator.parseObject(outputJson, "Output for ${completed.stepKey}")
            }.getOrNull() ?: return null
        }
        val decisionStatus = if (decision.approved) WorkflowApprovalStatus.APPROVED else WorkflowApprovalStatus.REJECTED
        if (!dao.decideAndTransitionApproval(
                approvalId, expectedDigest, decisionStatus, now(), decision.actor, decision.payloadJson,
            )
        ) return null
        if (!decision.approved) return run.id

        return executeFrom(
            run.id, plan, steps.map { if (it.id == cursor.id) it.copy(status = "RUNNING") else it },
            outputs, cursor.stepIndex, handlers.create(context), cursor.id, attempt.copy(status = "RUNNING"),
        )
    }

    private suspend fun executeFrom(
        runId: String,
        plan: WorkflowPlan,
        persistedSteps: List<WorkflowStepExecutionEntity>,
        outputs: MutableMap<String, JsonObject>,
        startIndex: Int,
        scopedHandlers: WorkflowStepHandlerRegistry,
        resumedStepId: String? = null,
        resumedAttempt: WorkflowStepAttemptEntity? = null,
    ): String {
        val specs = plan.steps.associateBy { it.key }
        for (step in persistedSteps.sortedBy { it.stepIndex }) {
            if (step.stepIndex < startIndex || step.status in setOf("SUCCEEDED", "SKIPPED", "CANCELLED")) continue
            val spec = specs[step.stepKey] ?: return fail(runId, step, null, "Step missing from persisted definition")
            val resumed = step.id == resumedStepId
            if (!resumed && step.status != "PENDING") return runId
            if (!resumed && spec.dependencies.any { dependency -> dependency !in outputs }) {
                check(dao.transitionStepStatus(runId, step.id, "PENDING", "SKIPPED", now()))
                continue
            }
            if (!resumed && spec.condition != null &&
                !WorkflowContractValidator.conditionMatches(spec.condition, outputs)
            ) {
                check(dao.transitionStepStatus(runId, step.id, "PENDING", "SKIPPED", now()))
                continue
            }
            val handler = scopedHandlers.resolve(spec.handlerType)
                ?: return fail(runId, step, resumedAttempt?.id, "No handler registered: ${spec.handlerType}")
            val input = WorkflowContractValidator.parseObject(spec.inputJson, "Input for ${spec.key}")
            val attempt = if (resumed) {
                resumedAttempt ?: return runId
            } else {
                val created = WorkflowStepAttemptEntity(
                    newId(), step.id, (dao.getAttempts(step.id).maxOfOrNull { it.attemptNumber } ?: 0) + 1,
                    "PENDING", spec.inputJson, null, null, false, now(), null,
                )
                if (!dao.insertAttempt(created)) return fail(runId, step, null, "Attempt creation rejected")
                if (!dao.transitionAttemptStatus(runId, step.id, created.id, "PENDING", "RUNNING", now())) {
                    return fail(runId, step, created.id, "Attempt activation rejected")
                }
                if (!dao.transitionStepStatus(runId, step.id, "PENDING", "RUNNING", now(), created.id)) {
                    return fail(runId, step, created.id, "Step activation rejected")
                }
                created.copy(status = "RUNNING")
            }
            if (resumed && (step.status != "RUNNING" || attempt.status != "RUNNING")) return runId

            if (!resumed && spec.requiresApproval) {
                when (approvalGate.authorize(runId, step, attempt, spec.inputJson)) {
                    WorkflowApprovalResult.PENDING -> {
                        check(dao.transitionAttemptStatus(
                            runId, step.id, attempt.id, "RUNNING", "WAITING_APPROVAL", now(),
                        ))
                        check(dao.transitionStepStatus(
                            runId, step.id, "RUNNING", "WAITING_APPROVAL", now(), attempt.id,
                        ))
                        check(dao.transitionRunStatus(runId, "RUNNING", "WAITING_APPROVAL", now()))
                        return runId
                    }
                    WorkflowApprovalResult.REJECTED -> {
                        check(dao.transitionAttemptStatus(
                            runId, step.id, attempt.id, "RUNNING", "CANCELLED", now(), finishedAt = now(),
                        ))
                        check(dao.transitionStepStatus(runId, step.id, "RUNNING", "CANCELLED", now(), attempt.id))
                        check(dao.transitionRunStatus(runId, "RUNNING", "CANCELLED", now()))
                        return runId
                    }
                    WorkflowApprovalResult.APPROVED -> Unit
                }
            }
            try {
                val output = handler.execute(input, attempt.id, workflowParameterDigest(spec.inputJson))
                WorkflowContractValidator.validateOutput(spec, output)
                val json = Json.encodeToString(JsonObject.serializer(), output)
                check(dao.transitionAttemptStatus(
                    runId, step.id, attempt.id, "RUNNING", "SUCCEEDED", now(),
                    outputJson = json, finishedAt = now(),
                ))
                check(dao.transitionStepStatus(runId, step.id, "RUNNING", "SUCCEEDED", now(), attempt.id, json))
                outputs[spec.key] = output
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                return fail(runId, step.copy(status = "RUNNING"), attempt.id, error.message ?: "Step failed")
            }
        }
        check(dao.transitionRunStatus(runId, "RUNNING", "COMPLETED", now()))
        return runId
    }

    private suspend fun fail(
        runId: String,
        step: WorkflowStepExecutionEntity,
        attemptId: String?,
        reason: String,
    ): String {
        if (attemptId != null) {
            dao.transitionAttemptStatus(
                runId, step.id, attemptId, "RUNNING", "FAILED", now(),
                error = reason, finishedAt = now(),
            )
        }
        dao.transitionStepStatus(runId, step.id, "PENDING", "FAILED", now(), attemptId, reason)
        dao.transitionStepStatus(runId, step.id, "RUNNING", "FAILED", now(), attemptId, reason)
        dao.transitionRunStatus(runId, "RUNNING", "FAILED", now(), reason)
        return runId
    }
}
