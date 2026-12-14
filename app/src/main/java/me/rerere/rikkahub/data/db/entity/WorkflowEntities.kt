package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Immutable workflow definition snapshot. A changed plan is stored as a new version. */
@Entity(
    tableName = "workflow_definition",
    primaryKeys = ["workflow_id", "version"],
)
data class WorkflowDefinitionEntity(
    @ColumnInfo(name = "workflow_id") val workflowId: String,
    val version: Int,
    val name: String,
    val description: String,
    @ColumnInfo(name = "definition_json") val definitionJson: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** Durable execution of one immutable workflow definition version. */
@Entity(
    tableName = "workflow_run",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowDefinitionEntity::class,
            parentColumns = ["workflow_id", "version"],
            childColumns = ["workflow_id", "definition_version"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["workflow_id", "definition_version"]),
        Index(value = ["status"]),
    ],
)
data class WorkflowRunEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workflow_id") val workflowId: String,
    @ColumnInfo(name = "definition_version") val definitionVersion: Int,
    val goal: String,
    val status: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** One resolved step in a run; step keys are stable and unique within that run. */
@Entity(
    tableName = "workflow_step_execution",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowRunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["run_id", "step_key"], unique = true),
        Index(value = ["run_id", "status"]),
        Index(value = ["run_id", "id"], unique = true),
    ],
)
data class WorkflowStepExecutionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "run_id") val runId: String,
    @ColumnInfo(name = "step_key") val stepKey: String,
    @ColumnInfo(name = "step_index") val stepIndex: Int,
    val status: String,
    @ColumnInfo(name = "input_json") val inputJson: String?,
    @ColumnInfo(name = "output_json") val outputJson: String?,
    val error: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** Append-only execution attempt. A retry creates a new attempt number. */
@Entity(
    tableName = "workflow_step_attempt",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowStepExecutionEntity::class,
            parentColumns = ["id"],
            childColumns = ["step_execution_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["step_execution_id", "attempt_number"], unique = true),
        Index(value = ["step_execution_id", "id"], unique = true),
    ],
)
data class WorkflowStepAttemptEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "step_execution_id") val stepExecutionId: String,
    @ColumnInfo(name = "attempt_number") val attemptNumber: Int,
    val status: String,
    @ColumnInfo(name = "input_json") val inputJson: String?,
    @ColumnInfo(name = "output_json") val outputJson: String?,
    val error: String?,
    @ColumnInfo(name = "outcome_unknown", defaultValue = "0") val outcomeUnknown: Boolean = false,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long?,
)

/** Immutable approval decision bound to a run, step, attempt and parameter digest. */
@Entity(
    tableName = "workflow_approval",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowRunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = WorkflowStepExecutionEntity::class,
            parentColumns = ["run_id", "id"],
            childColumns = ["run_id", "step_execution_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = WorkflowStepAttemptEntity::class,
            parentColumns = ["step_execution_id", "id"],
            childColumns = ["step_execution_id", "attempt_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["run_id", "status"]),
        Index(value = ["run_id", "step_execution_id"]),
        Index(value = ["step_execution_id", "attempt_id"]),
    ],
)
data class WorkflowApprovalEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "run_id") val runId: String,
    @ColumnInfo(name = "step_execution_id") val stepExecutionId: String,
    @ColumnInfo(name = "attempt_id") val attemptId: String,
    @ColumnInfo(name = "parameter_digest") val parameterDigest: String,
    val status: String,
    @ColumnInfo(name = "requested_at") val requestedAt: Long,
    @ColumnInfo(name = "decided_at") val decidedAt: Long?,
    @ColumnInfo(name = "decided_by") val decidedBy: String?,
    @ColumnInfo(name = "decision_payload") val decisionPayload: String?,
)

/** Append-only workflow transition, approval and result history. */
@Entity(
    tableName = "workflow_event",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowRunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = WorkflowStepExecutionEntity::class,
            parentColumns = ["run_id", "id"],
            childColumns = ["run_id", "step_execution_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = WorkflowStepAttemptEntity::class,
            parentColumns = ["step_execution_id", "id"],
            childColumns = ["step_execution_id", "attempt_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["run_id", "created_at"]),
        Index(value = ["run_id", "step_execution_id"]),
        Index(value = ["step_execution_id", "attempt_id"]),
        Index(value = ["step_execution_id"]),
        Index(value = ["attempt_id"]),
    ],
)
data class WorkflowEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "run_id") val runId: String,
    @ColumnInfo(name = "step_execution_id") val stepExecutionId: String?,
    @ColumnInfo(name = "attempt_id") val attemptId: String?,
    @ColumnInfo(name = "event_type") val eventType: String,
    @ColumnInfo(name = "from_status") val fromStatus: String?,
    @ColumnInfo(name = "to_status") val toStatus: String?,
    @ColumnInfo(name = "payload_json") val payloadJson: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)


/** Stable persisted approval decision values. */
object WorkflowApprovalStatus {
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}
