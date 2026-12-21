package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalEntity
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalStatus
import me.rerere.rikkahub.data.db.entity.WorkflowDefinitionEntity
import me.rerere.rikkahub.data.db.entity.WorkflowEventEntity
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepExecutionEntity

/** Persistence access for Workflow Engine. No destructive APIs are exposed. */
@Dao
abstract class WorkflowDAO {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    internal abstract suspend fun insertDefinition(definition: WorkflowDefinitionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    internal abstract suspend fun insertRun(run: WorkflowRunEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    internal abstract suspend fun insertStep(step: WorkflowStepExecutionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    internal abstract suspend fun insertAttemptInternal(attempt: WorkflowStepAttemptEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM workflow_step_attempt WHERE step_execution_id = :stepExecutionId AND outcome_unknown = 1)")
    internal abstract suspend fun hasUnknownOutcomeInternal(stepExecutionId: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM workflow_step_attempt WHERE step_execution_id = :stepExecutionId AND status = 'SUCCEEDED')")
    internal abstract suspend fun hasSuccessfulAttemptInternal(stepExecutionId: String): Boolean

    @Query("SELECT * FROM workflow_step_execution WHERE id = :stepExecutionId")
    internal abstract suspend fun getStepInternal(stepExecutionId: String): WorkflowStepExecutionEntity?

    @Transaction
    open suspend fun insertAttempt(attempt: WorkflowStepAttemptEntity): Boolean {
        if (attempt.outcomeUnknown || hasUnknownOutcomeInternal(attempt.stepExecutionId) ||
            hasSuccessfulAttemptInternal(attempt.stepExecutionId)
        ) return false
        val step = getStepInternal(attempt.stepExecutionId) ?: return false
        insertAttemptInternal(attempt)
        appendEvent(WorkflowEventEntity(
            runId = step.runId, stepExecutionId = step.id, attemptId = attempt.id,
            eventType = "ATTEMPT_CREATED", fromStatus = null, toStatus = attempt.status,
            payloadJson = null, createdAt = attempt.startedAt,
        ))
        return true
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    internal abstract suspend fun insertApproval(approval: WorkflowApprovalEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    internal abstract suspend fun appendEvent(event: WorkflowEventEntity): Long

    @Query(
        "SELECT EXISTS(SELECT 1 FROM workflow_approval a " +
            "INNER JOIN workflow_step_attempt t ON t.id = a.attempt_id AND t.step_execution_id = a.step_execution_id " +
            "INNER JOIN workflow_step_execution s ON s.id = a.step_execution_id AND s.run_id = a.run_id " +
            "INNER JOIN workflow_run r ON r.id = a.run_id " +
            "WHERE a.attempt_id = :attemptId AND a.parameter_digest = :parameterDigest " +
            "AND a.status = 'APPROVED' AND a.decided_at IS NOT NULL " +
            "AND t.status = 'RUNNING' AND t.outcome_unknown = 0 " +
            "AND s.status = 'RUNNING' AND r.status = 'RUNNING')"
    )
    abstract suspend fun isAttemptApprovalAuthorized(attemptId: String, parameterDigest: String): Boolean

    @Query("SELECT * FROM workflow_definition WHERE workflow_id = :workflowId ORDER BY version DESC")
    abstract suspend fun getDefinitions(workflowId: String): List<WorkflowDefinitionEntity>

    @Query("SELECT * FROM workflow_run WHERE id = :runId")
    abstract suspend fun getRun(runId: String): WorkflowRunEntity?

    @Query("SELECT * FROM workflow_run WHERE workflow_id = :workflowId ORDER BY created_at DESC")
    abstract suspend fun getRuns(workflowId: String): List<WorkflowRunEntity>

    /** Read-only global run history for the user-facing workflow history screen. */
    @Query("SELECT * FROM workflow_run ORDER BY created_at DESC, id DESC")
    abstract suspend fun getAllRuns(): List<WorkflowRunEntity>

    @Query("SELECT * FROM workflow_step_attempt WHERE outcome_unknown = 1 ORDER BY started_at ASC")
    internal abstract suspend fun getUnknownAttempts(): List<WorkflowStepAttemptEntity>

    @Query("SELECT * FROM workflow_run WHERE status = 'RUNNING' ORDER BY created_at ASC")
    internal abstract suspend fun getRunningRunsInternal(): List<WorkflowRunEntity>

    @Query(
        "SELECT a.* FROM workflow_step_attempt a INNER JOIN workflow_step_execution s " +
            "ON s.id = a.step_execution_id WHERE s.run_id = :runId AND a.status = 'RUNNING' " +
            "ORDER BY s.step_index ASC, a.attempt_number ASC"
    )
    internal abstract suspend fun getRunningAttemptsForRunInternal(runId: String): List<WorkflowStepAttemptEntity>

    @Query("SELECT * FROM workflow_step_attempt WHERE id = :attemptId AND step_execution_id = :stepExecutionId")
    internal abstract suspend fun getAttemptInternal(attemptId: String, stepExecutionId: String): WorkflowStepAttemptEntity?

    @Query("SELECT * FROM workflow_approval WHERE id = :approvalId")
    internal abstract suspend fun getApprovalInternal(approvalId: String): WorkflowApprovalEntity?

    @Query("SELECT * FROM workflow_approval WHERE id = :approvalId")
    abstract suspend fun getApproval(approvalId: String): WorkflowApprovalEntity?

    @Query("SELECT * FROM workflow_definition WHERE workflow_id = :workflowId AND version = :version LIMIT 1")
    abstract suspend fun getDefinition(workflowId: String, version: Int): WorkflowDefinitionEntity?

    @Query(
        "UPDATE workflow_approval SET status = :decisionStatus, decided_at = :decidedAt, " +
            "decided_by = :decidedBy, decision_payload = :decisionPayload " +
            "WHERE id = :approvalId AND status = 'PENDING' AND parameter_digest = :expectedDigest " +
            "AND decided_at IS NULL"
    )
    internal abstract suspend fun updateApprovalDecisionInternal(
        approvalId: String, expectedDigest: String, decisionStatus: String,
        decidedAt: Long, decidedBy: String, decisionPayload: String?,
    ): Int

    @Transaction
    open suspend fun decideApproval(
        approvalId: String, expectedDigest: String, decisionStatus: String,
        decidedAt: Long, decidedBy: String, decisionPayload: String? = null,
    ): Boolean {
        if (expectedDigest.isBlank() || decidedBy.isBlank()) return false
        if (decisionStatus !in setOf(WorkflowApprovalStatus.APPROVED, WorkflowApprovalStatus.REJECTED)) return false
        val approval = getApprovalInternal(approvalId) ?: return false
        if (approval.status != WorkflowApprovalStatus.PENDING ||
            approval.parameterDigest != expectedDigest || approval.decidedAt != null
        ) return false
        if (updateApprovalDecisionInternal(
                approvalId, expectedDigest, decisionStatus, decidedAt, decidedBy, decisionPayload,
            ) != 1
        ) return false
        appendEvent(WorkflowEventEntity(
            runId = approval.runId, stepExecutionId = approval.stepExecutionId,
            attemptId = approval.attemptId, eventType = "APPROVAL_DECIDED",
            fromStatus = WorkflowApprovalStatus.PENDING, toStatus = decisionStatus,
            payloadJson = decisionPayload, createdAt = decidedAt,
        ))
        return true
    }


    /**
     * Persist an approval decision and release/cancel its exact execution cursor atomically.
     * Only a run, step and attempt already waiting on this approval may be transitioned.
     */
    @Transaction
    open suspend fun decideAndTransitionApproval(
        approvalId: String,
        expectedDigest: String,
        decisionStatus: String,
        decidedAt: Long,
        decidedBy: String,
        decisionPayload: String? = null,
    ): Boolean {
        if (expectedDigest.isBlank() || decidedBy.isBlank()) return false
        if (decisionStatus !in setOf(WorkflowApprovalStatus.APPROVED, WorkflowApprovalStatus.REJECTED)) return false
        val approval = getApprovalInternal(approvalId) ?: return false
        if (approval.status != WorkflowApprovalStatus.PENDING ||
            approval.parameterDigest != expectedDigest || approval.decidedAt != null
        ) return false
        val run = getRun(approval.runId) ?: return false
        val step = getStepInternal(approval.stepExecutionId) ?: return false
        val attempt = getAttemptInternal(approval.attemptId, approval.stepExecutionId) ?: return false
        val expectedAttemptStatus = attempt.status
        if (step.runId != approval.runId || attempt.stepExecutionId != step.id ||
            run.status != "WAITING_APPROVAL" || step.status != "WAITING_APPROVAL" ||
            expectedAttemptStatus !in setOf("PENDING", "WAITING_APPROVAL") || attempt.outcomeUnknown
        ) return false

        val approved = decisionStatus == WorkflowApprovalStatus.APPROVED
        val nextStatus = if (approved) "RUNNING" else "CANCELLED"
        if (!WorkflowStatusPolicy.canTransitionAttempt(expectedAttemptStatus, nextStatus) ||
            !WorkflowStatusPolicy.canTransitionStep("WAITING_APPROVAL", nextStatus) ||
            !WorkflowStatusPolicy.canTransitionRun("WAITING_APPROVAL", nextStatus)
        ) return false

        check(updateApprovalDecisionInternal(
            approvalId, expectedDigest, decisionStatus, decidedAt, decidedBy, decisionPayload,
        ) == 1)
        check(updateAttemptStatusIfCurrent(
            step.id, attempt.id, expectedAttemptStatus, nextStatus,
            attempt.outputJson, if (approved) null else "Approval rejected",
            false, if (approved) null else decidedAt,
        ) == 1)
        check(updateStepStatusIfCurrent(
            run.id, step.id, "WAITING_APPROVAL", nextStatus, decidedAt,
        ) == 1)
        check(updateRunStatusIfCurrent(
            run.id, "WAITING_APPROVAL", nextStatus, decidedAt,
        ) == 1)

        appendEvent(WorkflowEventEntity(
            runId = run.id, stepExecutionId = step.id, attemptId = attempt.id,
            eventType = "APPROVAL_DECIDED", fromStatus = WorkflowApprovalStatus.PENDING,
            toStatus = decisionStatus, payloadJson = decisionPayload, createdAt = decidedAt,
        ))
        appendEvent(WorkflowEventEntity(
            runId = run.id, stepExecutionId = step.id, attemptId = attempt.id,
            eventType = "ATTEMPT_STATUS_CHANGED", fromStatus = expectedAttemptStatus,
            toStatus = nextStatus, payloadJson = null, createdAt = decidedAt,
        ))
        appendEvent(WorkflowEventEntity(
            runId = run.id, stepExecutionId = step.id, attemptId = attempt.id,
            eventType = "STEP_STATUS_CHANGED", fromStatus = "WAITING_APPROVAL",
            toStatus = nextStatus, payloadJson = null, createdAt = decidedAt,
        ))
        appendEvent(WorkflowEventEntity(
            runId = run.id, stepExecutionId = null, attemptId = null,
            eventType = "RUN_STATUS_CHANGED", fromStatus = "WAITING_APPROVAL",
            toStatus = nextStatus, payloadJson = null, createdAt = decidedAt,
        ))
        if (!approved) {
            for (pendingStep in getSteps(run.id).filter { it.status == "PENDING" }) {
                for (pendingAttempt in getAttempts(pendingStep.id).filter { it.status == "PENDING" }) {
                    check(updateAttemptStatusIfCurrent(
                        pendingStep.id, pendingAttempt.id, "PENDING", "CANCELLED",
                        pendingAttempt.outputJson, "Workflow approval rejected", false, decidedAt,
                    ) == 1)
                    appendEvent(WorkflowEventEntity(
                        runId = run.id, stepExecutionId = pendingStep.id, attemptId = pendingAttempt.id,
                        eventType = "ATTEMPT_STATUS_CHANGED", fromStatus = "PENDING",
                        toStatus = "CANCELLED", payloadJson = null, createdAt = decidedAt,
                    ))
                }
                check(updateStepStatusIfCurrent(run.id, pendingStep.id, "PENDING", "CANCELLED", decidedAt) == 1)
                appendEvent(WorkflowEventEntity(
                    runId = run.id, stepExecutionId = pendingStep.id, attemptId = null,
                    eventType = "STEP_STATUS_CHANGED", fromStatus = "PENDING",
                    toStatus = "CANCELLED", payloadJson = null, createdAt = decidedAt,
                ))
            }
        }
        return true
    }

    @Query("SELECT * FROM workflow_step_execution WHERE run_id = :runId ORDER BY step_index ASC")
    abstract suspend fun getSteps(runId: String): List<WorkflowStepExecutionEntity>

    @Query("SELECT * FROM workflow_step_attempt WHERE step_execution_id = :stepExecutionId ORDER BY attempt_number ASC")
    abstract suspend fun getAttempts(stepExecutionId: String): List<WorkflowStepAttemptEntity>

    @Query("SELECT * FROM workflow_approval WHERE step_execution_id = :stepExecutionId ORDER BY requested_at ASC")
    abstract suspend fun getApprovals(stepExecutionId: String): List<WorkflowApprovalEntity>

    @Query("SELECT * FROM workflow_event WHERE run_id = :runId ORDER BY id ASC")
    abstract suspend fun getEvents(runId: String): List<WorkflowEventEntity>

    /** Cancel only quiescent runs; an active RUNNING run must be stopped by its owning coroutine. */
    @Transaction
    open suspend fun cancelRun(runId: String, updatedAt: Long): Boolean {
        val run = getRun(runId) ?: return false
        if (run.status !in setOf("PLANNED", "WAITING_APPROVAL", "PAUSED")) return false
        for (step in getSteps(runId)) {
            if (step.status !in setOf("PENDING", "WAITING_APPROVAL")) continue
            for (attempt in getAttempts(step.id).filter { it.status in setOf("PENDING", "WAITING_APPROVAL") }) {
                check(updateAttemptStatusIfCurrent(
                    step.id, attempt.id, attempt.status, "CANCELLED", attempt.outputJson,
                    "Workflow cancelled", false, updatedAt,
                ) == 1)
                appendEvent(WorkflowEventEntity(
                    runId = runId, stepExecutionId = step.id, attemptId = attempt.id,
                    eventType = "ATTEMPT_STATUS_CHANGED", fromStatus = attempt.status,
                    toStatus = "CANCELLED", payloadJson = null, createdAt = updatedAt,
                ))
            }
            for (approval in getApprovals(step.id).filter { it.status == WorkflowApprovalStatus.PENDING }) {
                check(updateApprovalDecisionInternal(
                    approval.id, approval.parameterDigest, WorkflowApprovalStatus.REJECTED,
                    updatedAt, "workflow-cancelled", """{"reason":"workflow_cancelled"}""",
                ) == 1)
                appendEvent(WorkflowEventEntity(
                    runId = runId, stepExecutionId = step.id, attemptId = approval.attemptId,
                    eventType = "APPROVAL_DECIDED", fromStatus = WorkflowApprovalStatus.PENDING,
                    toStatus = WorkflowApprovalStatus.REJECTED,
                    payloadJson = """{"reason":"workflow_cancelled"}""", createdAt = updatedAt,
                ))
            }
            check(updateStepStatusIfCurrent(runId, step.id, step.status, "CANCELLED", updatedAt) == 1)
            appendEvent(WorkflowEventEntity(
                runId = runId, stepExecutionId = step.id, attemptId = null,
                eventType = "STEP_STATUS_CHANGED", fromStatus = step.status,
                toStatus = "CANCELLED", payloadJson = null, createdAt = updatedAt,
            ))
        }
        if (updateRunStatusIfCurrent(runId, run.status, "CANCELLED", updatedAt) != 1) return false
        appendEvent(WorkflowEventEntity(
            runId = runId, stepExecutionId = null, attemptId = null,
            eventType = "RUN_STATUS_CHANGED", fromStatus = run.status,
            toStatus = "CANCELLED", payloadJson = null, createdAt = updatedAt,
        ))
        return true
    }

    @Query(
        "UPDATE workflow_run SET status = :newStatus, updated_at = :updatedAt " +
            "WHERE id = :runId AND status = :expectedStatus"
    )
    internal abstract suspend fun updateRunStatusIfCurrent(
        runId: String,
        expectedStatus: String,
        newStatus: String,
        updatedAt: Long,
    ): Int

    @Query(
        "SELECT EXISTS(SELECT 1 FROM workflow_step_execution WHERE run_id = :runId " +
            "AND status NOT IN ('SUCCEEDED', 'SKIPPED', 'CANCELLED'))"
    )
    internal abstract suspend fun hasNonTerminalStepsInternal(runId: String): Boolean

    /**
     * Compare-and-set the run state and append its history event atomically.
     * A stale expected state returns false and never appends an event.
     */
    @Transaction
    open suspend fun transitionRunStatus(
        runId: String,
        expectedStatus: String,
        newStatus: String,
        updatedAt: Long,
        payloadJson: String? = null,
    ): Boolean {
        if (!WorkflowStatusPolicy.canTransitionRun(expectedStatus, newStatus)) return false
        if (newStatus == "COMPLETED" && hasNonTerminalStepsInternal(runId)) return false
        if (updateRunStatusIfCurrent(runId, expectedStatus, newStatus, updatedAt) != 1) return false
        appendEvent(
            WorkflowEventEntity(
                runId = runId,
                stepExecutionId = null,
                attemptId = null,
                eventType = "RUN_STATUS_CHANGED",
                fromStatus = expectedStatus,
                toStatus = newStatus,
                payloadJson = payloadJson,
                createdAt = updatedAt,
            )
        )
        return true
    }


    /**
     * Recover interrupted executions conservatively. A RUNNING attempt becomes FAILED with an
     * unknown external outcome; its step becomes FAILED and the run is paused. All state changes
     * and ordered history events are committed atomically. Recovery never replays side effects.
     */
    @Transaction
    open suspend fun recoverInterruptedRuns(updatedAt: Long): Int {
        var recovered = 0
        for (run in getRunningRunsInternal()) {
            for (attempt in getRunningAttemptsForRunInternal(run.id)) {
                if (updateAttemptStatusIfCurrent(
                        attempt.stepExecutionId, attempt.id, "RUNNING", "FAILED",
                        attempt.outputJson,
                        "Interrupted by process death; external outcome requires reconciliation",
                        true, updatedAt,
                    ) != 1
                ) continue
                appendEvent(WorkflowEventEntity(
                    runId = run.id, stepExecutionId = attempt.stepExecutionId, attemptId = attempt.id,
                    eventType = "ATTEMPT_INTERRUPTED", fromStatus = "RUNNING", toStatus = "FAILED",
                    payloadJson = """{"outcome_unknown":true}""", createdAt = updatedAt,
                ))
            }
            for (step in getSteps(run.id).filter { it.status == "RUNNING" }) {
                if (updateStepStatusIfCurrent(run.id, step.id, "RUNNING", "FAILED", updatedAt) != 1) continue
                appendEvent(WorkflowEventEntity(
                    runId = run.id, stepExecutionId = step.id, attemptId = null,
                    eventType = "STEP_INTERRUPTED", fromStatus = "RUNNING", toStatus = "FAILED",
                    payloadJson = null, createdAt = updatedAt,
                ))
            }
            if (updateRunStatusIfCurrent(run.id, "RUNNING", "PAUSED", updatedAt) == 1) {
                appendEvent(WorkflowEventEntity(
                    runId = run.id, stepExecutionId = null, attemptId = null,
                    eventType = "RUN_RECOVERED", fromStatus = "RUNNING", toStatus = "PAUSED",
                    payloadJson = """{"reason":"process_death"}""", createdAt = updatedAt,
                ))
                recovered++
            }
        }
        return recovered
    }

    /** Resolve an ambiguous attempt only with non-empty durable reconciliation evidence. */
    @Transaction
    open suspend fun reconcileUnknownAttempt(
        runId: String,
        stepExecutionId: String,
        attemptId: String,
        confirmedStatus: String,
        updatedAt: Long,
        finishedAt: Long,
        evidenceJson: String,
        outputJson: String? = null,
        error: String? = null,
    ): Boolean {
        if (confirmedStatus !in setOf("SUCCEEDED", "FAILED") || evidenceJson.isBlank()) return false
        val attempt = getAttemptInternal(attemptId, stepExecutionId) ?: return false
        if (!attempt.outcomeUnknown || attempt.status != "FAILED") return false
        if (updateAttemptStatusIfCurrent(
                stepExecutionId, attemptId, "FAILED", confirmedStatus,
                outputJson, if (confirmedStatus == "FAILED") error else null, false, finishedAt,
            ) != 1
        ) return false
        appendEvent(WorkflowEventEntity(
            runId = runId, stepExecutionId = stepExecutionId, attemptId = attemptId,
            eventType = "ATTEMPT_RECONCILED", fromStatus = "FAILED", toStatus = confirmedStatus,
            payloadJson = evidenceJson, createdAt = updatedAt,
        ))
        return true
    }

    @Query(
        "UPDATE workflow_step_execution SET status = :newStatus, updated_at = :updatedAt " +
            "WHERE run_id = :runId AND id = :stepExecutionId AND status = :expectedStatus"
    )
    internal abstract suspend fun updateStepStatusIfCurrent(
        runId: String,
        stepExecutionId: String,
        expectedStatus: String,
        newStatus: String,
        updatedAt: Long,
    ): Int

    /** Compare-and-set a step state and append its history event in one transaction. */
    @Transaction
    open suspend fun transitionStepStatus(
        runId: String,
        stepExecutionId: String,
        expectedStatus: String,
        newStatus: String,
        updatedAt: Long,
        attemptId: String? = null,
        payloadJson: String? = null,
    ): Boolean {
        if (!WorkflowStatusPolicy.canTransitionStep(expectedStatus, newStatus)) return false
        if (
            updateStepStatusIfCurrent(
                runId,
                stepExecutionId,
                expectedStatus,
                newStatus,
                updatedAt,
            ) != 1
        ) return false
        appendEvent(
            WorkflowEventEntity(
                runId = runId,
                stepExecutionId = stepExecutionId,
                attemptId = attemptId,
                eventType = "STEP_STATUS_CHANGED",
                fromStatus = expectedStatus,
                toStatus = newStatus,
                payloadJson = payloadJson,
                createdAt = updatedAt,
            )
        )
        return true
    }

    @Query(
        "UPDATE workflow_step_attempt SET status = :newStatus, output_json = :outputJson, " +
            "error = :error, outcome_unknown = :outcomeUnknown, finished_at = :finishedAt " +
            "WHERE id = :attemptId AND step_execution_id = :stepExecutionId AND status = :expectedStatus"
    )
    internal abstract suspend fun updateAttemptStatusIfCurrent(
        stepExecutionId: String,
        attemptId: String,
        expectedStatus: String,
        newStatus: String,
        outputJson: String?,
        error: String?,
        outcomeUnknown: Boolean,
        finishedAt: Long?,
    ): Int

    /** Compare-and-set an attempt and append its history event in one transaction. */
    @Transaction
    open suspend fun transitionAttemptStatus(
        runId: String,
        stepExecutionId: String,
        attemptId: String,
        expectedStatus: String,
        newStatus: String,
        updatedAt: Long,
        outputJson: String? = null,
        error: String? = null,
        outcomeUnknown: Boolean = false,
        finishedAt: Long? = null,
        payloadJson: String? = null,
    ): Boolean {
        if (!WorkflowStatusPolicy.canTransitionAttempt(expectedStatus, newStatus)) return false
        if (outcomeUnknown && newStatus != WorkflowStatusPolicy.FAILED) return false
        if (WorkflowStatusPolicy.isTerminalAttempt(newStatus) != (finishedAt != null)) return false
        if (
            updateAttemptStatusIfCurrent(
                stepExecutionId,
                attemptId,
                expectedStatus,
                newStatus,
                outputJson,
                error,
                outcomeUnknown,
                finishedAt,
            ) != 1
        ) return false
        appendEvent(
            WorkflowEventEntity(
                runId = runId,
                stepExecutionId = stepExecutionId,
                attemptId = attemptId,
                eventType = "ATTEMPT_STATUS_CHANGED",
                fromStatus = expectedStatus,
                toStatus = newStatus,
                payloadJson = payloadJson,
                createdAt = updatedAt,
            )
        )
        return true
    }
}

/** Explicit allow-list for persisted run, step and attempt transition edges. */
private object WorkflowStatusPolicy {
    const val FAILED = "FAILED"

    private val runEdges = setOf(
        "DRAFT" to "PLANNED", "DRAFT" to "CANCELLED",
        "PLANNED" to "RUNNING", "PLANNED" to "CANCELLED",
        "RUNNING" to "PAUSED", "RUNNING" to "WAITING_APPROVAL",
        "RUNNING" to "FAILED", "RUNNING" to "COMPLETED", "RUNNING" to "CANCELLED",
        "WAITING_APPROVAL" to "RUNNING", "WAITING_APPROVAL" to "PAUSED",
        "WAITING_APPROVAL" to "CANCELLED",
        "PAUSED" to "RUNNING", "PAUSED" to "CANCELLED",
    )
    private val stepEdges = setOf(
        "PENDING" to "RUNNING", "PENDING" to "SUCCEEDED", "PENDING" to "FAILED", "PENDING" to "SKIPPED",
        "PENDING" to "WAITING_APPROVAL", "PENDING" to "CANCELLED",
        "RUNNING" to "SUCCEEDED", "RUNNING" to "FAILED",
        "RUNNING" to "WAITING_APPROVAL", "RUNNING" to "CANCELLED",
        "WAITING_APPROVAL" to "RUNNING", "WAITING_APPROVAL" to "CANCELLED",
        "FAILED" to "PENDING", "FAILED" to "RUNNING", "FAILED" to "CANCELLED",
    )
    private val attemptEdges = setOf(
        "PENDING" to "RUNNING", "PENDING" to "CANCELLED",
        "RUNNING" to "SUCCEEDED", "RUNNING" to "FAILED",
        "RUNNING" to "WAITING_APPROVAL", "RUNNING" to "CANCELLED",
        "WAITING_APPROVAL" to "RUNNING", "WAITING_APPROVAL" to "CANCELLED",
    )

    fun canTransitionRun(from: String, to: String): Boolean = (from to to) in runEdges
    fun canTransitionStep(from: String, to: String): Boolean = (from to to) in stepEdges
    fun canTransitionAttempt(from: String, to: String): Boolean = (from to to) in attemptEdges

    fun isTerminalAttempt(status: String): Boolean =
        status in setOf("SUCCEEDED", FAILED, "CANCELLED")
}
