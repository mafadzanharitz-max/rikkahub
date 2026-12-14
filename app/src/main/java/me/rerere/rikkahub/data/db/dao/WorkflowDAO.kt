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

    @Query("SELECT * FROM workflow_step_execution WHERE id = :stepExecutionId")
    internal abstract suspend fun getStepInternal(stepExecutionId: String): WorkflowStepExecutionEntity?

    @Transaction
    open suspend fun insertAttempt(attempt: WorkflowStepAttemptEntity): Boolean {
        if (attempt.outcomeUnknown || hasUnknownOutcomeInternal(attempt.stepExecutionId)) return false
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

    @Query("SELECT * FROM workflow_definition WHERE workflow_id = :workflowId ORDER BY version DESC")
    abstract suspend fun getDefinitions(workflowId: String): List<WorkflowDefinitionEntity>

    @Query("SELECT * FROM workflow_run WHERE id = :runId")
    abstract suspend fun getRun(runId: String): WorkflowRunEntity?

    @Query("SELECT * FROM workflow_run WHERE workflow_id = :workflowId ORDER BY created_at DESC")
    abstract suspend fun getRuns(workflowId: String): List<WorkflowRunEntity>

    @Query("SELECT * FROM workflow_approval WHERE id = :approvalId")
    internal abstract suspend fun getApprovalInternal(approvalId: String): WorkflowApprovalEntity?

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

    @Query("SELECT * FROM workflow_step_execution WHERE run_id = :runId ORDER BY step_index ASC")
    abstract suspend fun getSteps(runId: String): List<WorkflowStepExecutionEntity>

    @Query("SELECT * FROM workflow_step_attempt WHERE step_execution_id = :stepExecutionId ORDER BY attempt_number ASC")
    abstract suspend fun getAttempts(stepExecutionId: String): List<WorkflowStepAttemptEntity>

    @Query("SELECT * FROM workflow_approval WHERE step_execution_id = :stepExecutionId ORDER BY requested_at ASC")
    abstract suspend fun getApprovals(stepExecutionId: String): List<WorkflowApprovalEntity>

    @Query("SELECT * FROM workflow_event WHERE run_id = :runId ORDER BY id ASC")
    abstract suspend fun getEvents(runId: String): List<WorkflowEventEntity>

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

/**
 * Guards known states and terminal records. The complete non-terminal transition graph remains
 * deliberately unencoded until each resume/retry/reconciliation edge has an accepted policy.
 */
private object WorkflowStatusPolicy {
    const val FAILED = "FAILED"

    private val runStatuses = setOf(
        "DRAFT",
        "PLANNED",
        "RUNNING",
        "WAITING_APPROVAL",
        "PAUSED",
        FAILED,
        "COMPLETED",
        "CANCELLED",
    )
    private val stepStatuses = setOf(
        "PENDING",
        "RUNNING",
        "SUCCEEDED",
        FAILED,
        "SKIPPED",
        "WAITING_APPROVAL",
        "CANCELLED",
    )
    private val attemptStatuses = setOf(
        "PENDING",
        "RUNNING",
        "SUCCEEDED",
        FAILED,
        "WAITING_APPROVAL",
        "CANCELLED",
    )

    fun canTransitionRun(from: String, to: String): Boolean =
        from in runStatuses && to in runStatuses && from != to &&
            from !in setOf("COMPLETED", "CANCELLED")

    fun canTransitionStep(from: String, to: String): Boolean =
        from in stepStatuses && to in stepStatuses && from != to &&
            from !in setOf("SUCCEEDED", "SKIPPED", "CANCELLED")

    fun canTransitionAttempt(from: String, to: String): Boolean =
        from in attemptStatuses && to in attemptStatuses && from != to &&
            from !in setOf("SUCCEEDED", FAILED, "CANCELLED")

    fun isTerminalAttempt(status: String): Boolean =
        status in setOf("SUCCEEDED", FAILED, "CANCELLED")
}
