package me.rerere.rikkahub.workflow

import me.rerere.rikkahub.data.db.dao.WorkflowDAO
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity

data class WorkflowReconciliation(
    val confirmedStatus: String,
    val evidenceJson: String,
    val outputJson: String? = null,
    val error: String? = null,
)
interface WorkflowReconciliationProvider {
    suspend fun reconcile(attempt: WorkflowStepAttemptEntity, stepKey: String): WorkflowReconciliation?
}
class NoopWorkflowReconciliationProvider : WorkflowReconciliationProvider {
    override suspend fun reconcile(attempt: WorkflowStepAttemptEntity, stepKey: String): WorkflowReconciliation? = null
}

class WorkflowStartupRecoveryRunner(
    private val dao: WorkflowDAO,
    private val reconciliationProvider: WorkflowReconciliationProvider,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun run(): Int {
        val recovered = dao.recoverInterruptedRuns(now())
        var reconciled = 0
        for (attempt in dao.getUnknownAttempts()) {
            val step = dao.getStepInternal(attempt.stepExecutionId) ?: continue
            val evidence = reconciliationProvider.reconcile(attempt, step.stepKey) ?: continue
            if (dao.reconcileUnknownAttempt(
                runId = step.runId, stepExecutionId = step.id, attemptId = attempt.id,
                confirmedStatus = evidence.confirmedStatus, updatedAt = now(), finishedAt = now(),
                evidenceJson = evidence.evidenceJson, outputJson = evidence.outputJson, error = evidence.error,
            )) reconciled++
        }
        return recovered + reconciled
    }
}
