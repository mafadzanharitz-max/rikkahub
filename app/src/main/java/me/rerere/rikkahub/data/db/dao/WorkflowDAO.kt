package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import me.rerere.rikkahub.data.db.entity.WorkflowApprovalEntity
import me.rerere.rikkahub.data.db.entity.WorkflowDefinitionEntity
import me.rerere.rikkahub.data.db.entity.WorkflowEventEntity
import me.rerere.rikkahub.data.db.entity.WorkflowRunEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity
import me.rerere.rikkahub.data.db.entity.WorkflowStepExecutionEntity

/** Persistence access for the initial Workflow Engine foundation. No destructive APIs are exposed. */
@Dao
interface WorkflowDAO {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDefinition(definition: WorkflowDefinitionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRun(run: WorkflowRunEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStep(step: WorkflowStepExecutionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttempt(attempt: WorkflowStepAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertApproval(approval: WorkflowApprovalEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun appendEvent(event: WorkflowEventEntity): Long

    @Query("SELECT * FROM workflow_definition WHERE workflow_id = :workflowId ORDER BY version DESC")
    suspend fun getDefinitions(workflowId: String): List<WorkflowDefinitionEntity>

    @Query("SELECT * FROM workflow_run WHERE id = :runId")
    suspend fun getRun(runId: String): WorkflowRunEntity?

    @Query("SELECT * FROM workflow_run WHERE workflow_id = :workflowId ORDER BY created_at DESC")
    suspend fun getRuns(workflowId: String): List<WorkflowRunEntity>

    @Query("SELECT * FROM workflow_step_execution WHERE run_id = :runId ORDER BY step_index ASC")
    suspend fun getSteps(runId: String): List<WorkflowStepExecutionEntity>

    @Query("SELECT * FROM workflow_step_attempt WHERE step_execution_id = :stepExecutionId ORDER BY attempt_number ASC")
    suspend fun getAttempts(stepExecutionId: String): List<WorkflowStepAttemptEntity>

    @Query("SELECT * FROM workflow_approval WHERE step_execution_id = :stepExecutionId ORDER BY requested_at ASC")
    suspend fun getApprovals(stepExecutionId: String): List<WorkflowApprovalEntity>

    @Query("SELECT * FROM workflow_event WHERE run_id = :runId ORDER BY id ASC")
    suspend fun getEvents(runId: String): List<WorkflowEventEntity>
}
